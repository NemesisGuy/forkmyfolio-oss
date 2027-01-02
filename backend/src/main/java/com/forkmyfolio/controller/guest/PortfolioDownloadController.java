package com.forkmyfolio.controller.guest;

import com.forkmyfolio.advice.SkipApiResponseWrapper;
import com.forkmyfolio.aop.TrackVisitor;
import com.forkmyfolio.exception.ResourceNotFoundException;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.enums.ExportVisibility;
import com.forkmyfolio.model.enums.VisitorStatType;
import com.forkmyfolio.cache.StampedeGuard;
import com.forkmyfolio.service.PortfolioService;
import com.forkmyfolio.service.PresentationConfigService;
import com.forkmyfolio.service.UserService;
import com.forkmyfolio.service.impl.ExportContentService;
import com.forkmyfolio.model.enums.PresentationFormat;
import com.forkmyfolio.service.pdf.PresentationContext;
import com.forkmyfolio.service.impl.MarkdownGenerationService;
import com.forkmyfolio.service.impl.PdfGenerationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@RestController
@RequestMapping("/api/v1/portfolios")
@CrossOrigin(origins = "${app.cors.allowed-origins}")
@Tag(name = "Public Portfolios", description = "Endpoints for viewing public user portfolios.")
@RequiredArgsConstructor
public class PortfolioDownloadController {

        private final PdfGenerationService pdfGenerationService;
        private final MarkdownGenerationService markdownGenerationService;
        private final PortfolioService portfolioService;
        private final UserService userService;
        private final CacheManager cacheManager;
        private final StampedeGuard stampedeGuard;
        private final PresentationConfigService presentationConfigService;
        private final ExportContentService exportContentService;

        /** §27m: public-portfolio JSON cache (content-hash source for PDF keys). */
        private static final String PORTFOLIO_CACHE = "publicPortfolios";

        /** §27m: rendered-PDF cache (public audience only; see downloadPortfolioAsPdf). */
        private static final String PDF_CACHE = "pdfDownloads";

        /** §27m: cached PDF payload (bytes + download filename). */
        record CachedPdf(byte[] content, String filename) {
        }

        /** §27m: cache lookup result + its X-Cache outcome (HIT/MISS). */
        record PdfCacheResult(CachedPdf pdf, String outcome) {
        }

        /**
         * Phase 8 (PRV-1): resolves the export visibility contract for a
         * download request. Guests and authenticated non-owners always get
         * {@link ExportVisibility#PUBLIC} (identical filters to the public
         * portfolio pages); ONLY the authenticated owner themselves gets
         * {@link ExportVisibility#OWNER}. Authentication never grants
         * another user's hidden content. The ownership identity comparison
         * lives in {@link UserService} (NAG-01: controllers never touch
         * entity state directly).
         */
        private ExportVisibility resolveVisibility(User portfolioOwner) {
                return userService.isCurrentUser(portfolioOwner)
                                ? ExportVisibility.OWNER
                                : ExportVisibility.PUBLIC;
        }

        @GetMapping("/{slug}/pdf")
        @Operation(summary = "Download a user's portfolio as a PDF", description = "Generates and downloads a PDF version of the user's portfolio using a specified template.")
        @SkipApiResponseWrapper // This response is a file stream, not JSON, so we skip the standard wrapper.
        @TrackVisitor(VisitorStatType.PDF_DOWNLOAD)
        public ResponseEntity<byte[]> downloadPortfolioAsPdf(
                        @Parameter(description = "The unique, URL-friendly slug of the user.", example = "jane-doe") @PathVariable String slug,
                        @Parameter(description = "The name of the PDF template to use.", example = "modern") @RequestParam(defaultValue = "modern") String template) {

                // FIX: Adhere to architectural rules. Controller fetches the entity, service
                // operates on it.
                User user = portfolioService.getPublicPortfolioUserBySlug(slug);
                ExportVisibility visibility = resolveVisibility(user);

                // §27m: PUBLIC downloads are cached in Redis, keyed by a hash of
                // the already-cached public portfolio JSON — any content edit
                // evicts that JSON, which re-keys the PDF automatically (no
                // separate invalidation wiring). Rendering a PDF is our most
                // expensive per-request work (~0.5-2s), so repeat downloads
                // (recruiters, bursts after a deploy) become a cache HIT.
                // OWNER requests always BYPASS (fresh render, hidden content).
                // The pdfDownloads TTL (10 min) backstops the one input the
                // hash cannot see: template/cover-letter settings changes.
                if (visibility == ExportVisibility.PUBLIC) {
                        PdfCacheResult cached = tryPublicPdfCache(slug, user, template);
                        if (cached != null) {
                                return pdfResponse(cached.pdf().content(), cached.pdf().filename(), cached.outcome());
                        }
                }

                PdfGenerationService.PdfFile pdfFile = generatePdfForVisibility(user, template, visibility);
                String outcome = storePublicPdfIfApplicable(slug, visibility, pdfFile);
                return pdfResponse(pdfFile.content(), pdfFile.suggestedFilename(), outcome);
        }

        @GetMapping("/{slug}/markdown")
        @Operation(summary = "Download a user's portfolio as a Markdown file", description = "Generates and downloads a GitHub-friendly Markdown (.md) version of the user's portfolio.")
        @SkipApiResponseWrapper // This response is a file stream, not JSON
        @TrackVisitor(VisitorStatType.MARKDOWN_DOWNLOAD)
        public ResponseEntity<byte[]> downloadPortfolioAsMarkdown(
                        @Parameter(description = "The unique, URL-friendly slug of the user.", example = "jane-doe") @PathVariable String slug) {

                // FIX: Adhere to architectural rules. Controller fetches the entity, service
                // operates on it.
                User user = portfolioService.getPublicPortfolioUserBySlug(slug);
                MarkdownGenerationService.MarkdownFile mdFile = generateMarkdownForVisibility(user, resolveVisibility(user));

                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.parseMediaType("text/markdown;charset=UTF-8"));
                headers.setContentDisposition(org.springframework.http.ContentDisposition.attachment()
                                .filename(mdFile.suggestedFilename())
                                .build());

                return ResponseEntity.ok()
                                .headers(headers)
                                .contentLength(mdFile.content().length)
                                .body(mdFile.content());
        }

        /**
         * §27q: OWNER-ONLY versioned downloads — the authenticated owner can
         * pull either saved Presentation format (Brief CV / Full CV) as PDF
         * or Markdown at any time. Non-owners/guests get the same
         * indistinguishable 404 as the cover-letter endpoint (no existence
         * oracle). Guests' homepage version is governed separately by
         * {@code export.mode.public} inside the standard export path.
         */
        @GetMapping("/{slug}/presentation/{format}/pdf")
        @Operation(summary = "Download one presentation version (owner only) as PDF")
        @SkipApiResponseWrapper
        public ResponseEntity<byte[]> downloadPresentationPdf(
                        @Parameter(description = "The unique, URL-friendly slug of the user.", example = "jane-doe") @PathVariable String slug,
                        @Parameter(description = "Presentation format: BRIEF or FULL.", example = "BRIEF") @PathVariable String format) {
                User user = requireOwner(slug);
                PresentationFormat fmt = strictDownloadFormat(format);
                PdfGenerationService.PdfFile pdfFile = pdfGenerationService.generatePortfolioPdf(
                                user, ExportVisibility.OWNER,
                                presentationConfigService.resolve(user, fmt));
                return pdfResponse(pdfFile.content(), pdfFile.suggestedFilename(), "BYPASS");
        }

        @GetMapping("/{slug}/presentation/{format}/markdown")
        @Operation(summary = "Download one presentation version (owner only) as Markdown")
        @SkipApiResponseWrapper
        public ResponseEntity<byte[]> downloadPresentationMarkdown(
                        @Parameter(description = "The unique, URL-friendly slug of the user.", example = "jane-doe") @PathVariable String slug,
                        @Parameter(description = "Presentation format: BRIEF or FULL.", example = "BRIEF") @PathVariable String format) {
                User user = requireOwner(slug);
                PresentationFormat fmt = strictDownloadFormat(format);
                MarkdownGenerationService.MarkdownFile mdFile = markdownGenerationService.generatePortfolioMarkdown(
                                user, ExportVisibility.OWNER,
                                presentationConfigService.resolve(user, fmt));
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.parseMediaType("text/markdown;charset=UTF-8"));
                headers.setContentDisposition(org.springframework.http.ContentDisposition.attachment()
                                .filename(mdFile.suggestedFilename())
                                .build());
                return ResponseEntity.ok()
                                .headers(headers)
                                .contentLength(mdFile.content().length)
                                .body(mdFile.content());
        }

        private User requireOwner(String slug) {
                User user = portfolioService.getPublicPortfolioUserBySlug(slug);
                if (!userService.isCurrentUser(user)) {
                        throw new ResourceNotFoundException("Portfolio not found: " + slug);
                }
                return user;
        }

        private static PresentationFormat strictDownloadFormat(String raw) {
                if (raw == null || raw.isBlank()) {
                        throw new ResourceNotFoundException("Portfolio not found");
                }
                try {
                        PresentationFormat fmt = PresentationFormat.valueOf(raw.trim().toUpperCase());
                        if (fmt == PresentationFormat.WEBSITE) {
                                throw new ResourceNotFoundException("Portfolio not found");
                        }
                        return fmt;
                } catch (IllegalArgumentException invalid) {
                        throw new ResourceNotFoundException("Portfolio not found");
                }
        }

        /**
         * §27q: OWNER downloads honour the saved Presentation format chosen
         * by {@code export.mode} (BRIEF → Brief presentation context,
         * otherwise the legacy preferences path). PUBLIC downloads never
         * consult presentation config (PRV-1) — the guest version is the
         * explicit {@code export.mode.public} setting resolved inside
         * {@code ExportContentService}.
         */
        private PdfGenerationService.PdfFile generatePdfForVisibility(User user, String template,
                        ExportVisibility visibility) {
                if (visibility == ExportVisibility.OWNER) {
                        PresentationFormat fmt = ownerDownloadFormat(user);
                        if (fmt != null) {
                                return pdfGenerationService.generatePortfolioPdf(user, visibility,
                                                presentationConfigService.resolve(user, fmt));
                        }
                }
                return pdfGenerationService.generatePortfolioPdf(user, template, visibility);
        }

        private MarkdownGenerationService.MarkdownFile generateMarkdownForVisibility(User user,
                        ExportVisibility visibility) {
                if (visibility == ExportVisibility.OWNER) {
                        PresentationFormat fmt = ownerDownloadFormat(user);
                        if (fmt != null) {
                                return markdownGenerationService.generatePortfolioMarkdown(user, visibility,
                                                presentationConfigService.resolve(user, fmt));
                        }
                }
                return markdownGenerationService.generatePortfolioMarkdown(user, visibility);
        }

        /**
         * §27q: BRIEF only when the owner's own {@code export.mode} preference
         * is explicitly BRIEF (Export Settings radio) — resolve() alone
         * cannot distinguish that from its BRIEF-format default, so the
         * service reads the raw setting. FULL/absent → null (legacy path).
         */
        private PresentationFormat ownerDownloadFormat(User user) {
                try {
                        if (exportContentService.resolveOwnerExportMode(user)
                                        == com.forkmyfolio.model.enums.ExportMode.BRIEF) {
                                return PresentationFormat.BRIEF;
                        }
                } catch (RuntimeException ignored) {
                        // Preference lookup must never break a download.
                }
                return null;
        }

        /**
         * Phase 0.19: downloads the owner's cover letter as its own PDF
         * (owner-only export toggle "Separate download tile").
         *
         * <p>
         * PRV-1: cover letter content is owner-personal. Any authenticated
         * non-owner or guest is answered with an indistinguishable 404 (not
         * a 403, so existence/setting state is never enumerable through
         * probes). Valid owners who have not enabled SEPARATE mode, or who
         * have no cover letter text, also receive the same 404 from the
         * generation service.
         *
         * <p>
         * Deliberately NOT annotated {@code @TrackVisitor}: the tracking
         * aspect counts anonymous visitors only, and this endpoint is only
         * reachable by the authenticated owner (everyone else 404s), so an
         * annotation could never fire anyway.
         */
        @GetMapping("/{slug}/cover-letter")
        @Operation(summary = "Download the owner's cover letter as a PDF",
                description = "Owner-only export of the cover letter configured in Profile & Account. "
                        + "Optional 'company' and 'role' query parameters replace the "
                        + "{{company}} / {{role}} placeholders at download time.")
        @SkipApiResponseWrapper // This response is a file stream, not JSON, so we skip the standard wrapper.
        public ResponseEntity<byte[]> downloadCoverLetter(
                        @Parameter(description = "The unique, URL-friendly slug of the user.", example = "jane-doe") @PathVariable String slug,
                        @Parameter(description = "Optional value replacing {{company}} placeholders.", example = "Acme Corp") @RequestParam(defaultValue = "") String company,
                        @Parameter(description = "Optional value replacing {{role}} placeholders.", example = "Backend Engineer") @RequestParam(defaultValue = "") String role) {

                // Architectural rule: controller fetches the entity, service operates on it.
                User user = portfolioService.getPublicPortfolioUserBySlug(slug);
                if (!userService.isCurrentUser(user)) {
                        throw new ResourceNotFoundException("Portfolio not found: " + slug);
                }

                PdfGenerationService.PdfFile pdfFile = pdfGenerationService.generateCoverLetterPdf(user,
                                company, role);

                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_PDF);
                headers.setContentDisposition(org.springframework.http.ContentDisposition.attachment()
                                .filename(pdfFile.suggestedFilename())
                                .build());

                return ResponseEntity.ok()
                                .headers(headers)
                                .contentLength(pdfFile.content().length)
                                .body(pdfFile.content());
        }

        // ------------------------------------------------------------------
        // §27m: public PDF cache (content-hash keyed, single-flight)
        // ------------------------------------------------------------------

        /**
         * Returns the cached public PDF for {@code slug}, generating and
         * caching it under the stampede lock on a miss. Returns {@code null}
         * when caching is not applicable right now (public JSON not yet
         * cached — a normal page view warms it) so the caller generates
         * directly (X-Cache: BYPASS).
         */
        private PdfCacheResult tryPublicPdfCache(String slug, User user, String template) {
                String contentHash = publicContentHash(slug);
                if (contentHash == null) {
                        return null;
                }
                String pdfKey = pdfKeyFor(slug, contentHash);
                Cache pdfCache = cacheManager.getCache(PDF_CACHE);
                if (pdfCache == null) {
                        return null;
                }
                CachedPdf hit = getCachedPdf(pdfCache, pdfKey);
                if (hit != null) {
                        return new PdfCacheResult(hit, "HIT");
                }
                StampedeGuard.LockHandle lock = stampedeGuard.tryAcquire("lock:stampede:pdfDownloads:" + pdfKey);
                if (lock == null) {
                        CachedPdf awaited = stampedeGuard.awaitValue(() -> getCachedPdf(pdfCache, pdfKey), 25, 100);
                        return awaited != null ? new PdfCacheResult(awaited, "HIT") : null;
                }
                try {
                        CachedPdf rechecked = getCachedPdf(pdfCache, pdfKey);
                        if (rechecked != null) {
                                return new PdfCacheResult(rechecked, "HIT");
                        }
                        PdfGenerationService.PdfFile pdfFile = pdfGenerationService.generatePortfolioPdf(user,
                                        template, ExportVisibility.PUBLIC);
                        CachedPdf fresh = new CachedPdf(pdfFile.content(), pdfFile.suggestedFilename());
                        safePdfPut(pdfCache, pdfKey, fresh);
                        return new PdfCacheResult(fresh, "MISS");
                } finally {
                        stampedeGuard.release(lock);
                }
        }

        /**
         * After a direct generation (lock timeout / cold-JSON fallback),
         * best-effort store the result for the next requester. Returns the
         * X-Cache outcome: BYPASS for owner/uncacheable, MISS otherwise
         * (the caller already rendered fresh bytes for this request).
         */
        private String storePublicPdfIfApplicable(String slug, ExportVisibility visibility,
                        PdfGenerationService.PdfFile pdfFile) {
                if (visibility != ExportVisibility.PUBLIC) {
                        return "BYPASS";
                }
                String contentHash = publicContentHash(slug);
                if (contentHash == null) {
                        return "BYPASS";
                }
                Cache pdfCache = cacheManager.getCache(PDF_CACHE);
                if (pdfCache != null) {
                        safePdfPut(pdfCache, pdfKeyFor(slug, contentHash),
                                        new CachedPdf(pdfFile.content(), pdfFile.suggestedFilename()));
                }
                return "MISS";
        }

        private CachedPdf getCachedPdf(Cache pdfCache, String pdfKey) {
                try {
                        Cache.ValueWrapper wrapper = pdfCache.get(pdfKey);
                        return (wrapper != null && wrapper.get() instanceof CachedPdf pdf) ? pdf : null;
                } catch (RuntimeException e) {
                        return null;
                }
        }

        private void safePdfPut(Cache pdfCache, String pdfKey, CachedPdf pdf) {
                try {
                        pdfCache.put(pdfKey, pdf);
                } catch (RuntimeException e) {
                        // Redis hiccup: serve the freshly rendered PDF uncached.
                }
        }

        private static String pdfKeyFor(String slug, String contentHash) {
                return slug + ":PUBLIC:" + contentHash;
        }

        /** SHA-256 of the cached public portfolio JSON, or null when it is not cached. */
        private String publicContentHash(String slug) {
                Cache backups = cacheManager.getCache(PORTFOLIO_CACHE);
                if (backups == null) {
                        return null;
                }
                String json;
                try {
                        Cache.ValueWrapper wrapper = backups.get(slug);
                        json = (wrapper != null && wrapper.get() instanceof String s) ? s : null;
                } catch (RuntimeException e) {
                        return null;
                }
                if (json == null) {
                        return null;
                }
                try {
                        byte[] digest = MessageDigest.getInstance("SHA-256")
                                        .digest(json.getBytes(StandardCharsets.UTF_8));
                        return HexFormat.of().formatHex(digest);
                } catch (NoSuchAlgorithmException e) {
                        return null;
                }
        }

        private ResponseEntity<byte[]> pdfResponse(byte[] content, String filename, String cacheOutcome) {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_PDF);
                headers.setContentDisposition(org.springframework.http.ContentDisposition.attachment()
                                .filename(filename)
                                .build());
                headers.set("X-Cache", cacheOutcome);
                return ResponseEntity.ok()
                                .headers(headers)
                                .contentLength(content.length)
                                .body(content);
        }
}