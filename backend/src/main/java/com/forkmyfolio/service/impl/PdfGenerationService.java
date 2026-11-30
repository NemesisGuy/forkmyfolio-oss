package com.forkmyfolio.service.impl;

import com.forkmyfolio.exception.ResourceNotFoundException;
import com.forkmyfolio.model.*;
import com.forkmyfolio.model.enums.CoverLetterExportMode;
import com.forkmyfolio.model.enums.ExportVisibility;
import com.forkmyfolio.repository.SettingRepository;
import com.forkmyfolio.service.UserService;
import com.forkmyfolio.service.pdf.PortfolioData;
import com.forkmyfolio.service.pdf.PresentationContext;
import com.forkmyfolio.service.pdf.templates.*;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PdfGenerationService {


    //<editor-fold desc="Color & Font Constants">
    // These are public so templates can access them easily.
    public static final Color PRIMARY_COLOR = new Color(34, 49, 63);
    public static final Color SECONDARY_COLOR = new Color(128, 128, 128);
    public static final Color ACCENT_COLOR = new Color(52, 152, 219);
    public static final Color SIDEBAR_BG = new Color(245, 245, 245);
    public static final Color SIDEBAR_TEXT = new Color(51, 51, 51);
    public static final Color SKILL_EXPERT_COLOR = new Color(22, 160, 133);      // #16A085 (Teal Green)
    //</editor-fold>
    public static final Color SKILL_ADVANCED_COLOR = new Color(52, 152, 219);    // #3498DB (Soft Blue)
    public static final Color SKILL_INTERMEDIATE_COLOR = new Color(241, 196, 15); // #F1C40F (Golden Yellow)
    public static final Color SKILL_BEGINNER_COLOR = new Color(231, 76, 60);     // #E74C3C (Soft Red)
    private static final Logger log = LoggerFactory.getLogger(PdfGenerationService.class);
    //<editor-fold desc="Dependencies">
    // Phase 8 (PRV-1): section/content selection is centralized in the
    // shared ExportContentService; this service only resolves the template
    // and renders the resulting PortfolioData.
    private final ExportContentService exportContentService;
    private final SettingRepository settingRepository;
    private final UserService userService;

    //</editor-fold>
    // A map to hold available templates. This makes adding new ones easy.
    // Phase 8 (8.2): "metro-dark" was REMOVED from the selectable registry
    // (canvas-wide background fill renders unreliably across PDF viewers and
    // printers). Existing users with a saved "metro-dark" preference are
    // transparently aliased to "metro-light" at resolution time — never a
    // hard failure. The MetroDarkTemplate class file is retained so
    // previously generated artefacts remain reproducible.
    private final Map<String, PortfolioPdfTemplate> templates = Map.of(
            "modern", newTemplate(ModernTemplate::new),
            "elegance", newTemplate(EleganceTemplate::new),
            "classic", newTemplate(ClassicTemplate::new),
            "metro-light", newTemplate(MetroLightTemplate::new),
            "executive", newTemplate(ExecutiveTemplate::new),
            "modern-minimal", newTemplate(ModernMinimalTemplate::new),
            "technical", newTemplate(TechnicalTemplate::new),
            "business-card", new BusinessCardTemplate()
    );

    /**
     * Phase 8 (8.2): constructs a template whose font setup happens in the
     * constructor (checked {@link IOException}). A failure here is a
     * deployment-time configuration error, not a per-request concern, so it
     * fails loudly at bean construction.
     */
    private static PortfolioPdfTemplate newTemplate(TemplateFactory factory) {
        try {
            return factory.create();
        } catch (IOException | DocumentException e) {
            throw new IllegalStateException("Failed to initialise PDF template", e);
        }
    }

    @FunctionalInterface
    private interface TemplateFactory {
        PortfolioPdfTemplate create() throws IOException, DocumentException;
    }

    private static BaseFont loadOptionalFontFromResource(String resourcePath) {
        try (InputStream is = Thread.currentThread().getContextClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) {
                log.warn("Font resource not found on classpath: '{}'. Icons may not display.", resourcePath);
                return null;
            }
            byte[] fontBytes = is.readAllBytes();
            // Phase 0.12 (OpenPDF migration): byte[]-based embedded font
            // creation; the resource path doubles as the cache key. IDENTITY_H
            // keeps the icon code points (private-use area) renderable.
            return BaseFont.createFont(resourcePath, BaseFont.IDENTITY_H, true, false, fontBytes, null);
        } catch (IOException | DocumentException e) {
            log.error("Failed to load font resource '{}': {}", resourcePath, e.getMessage(), e);
            return null;
        }
    }

    /**
     * Returns a list of available template names.
     *
     * @return A list of strings representing the template keys.
     */
    public List<String> getAvailableTemplateNames() {
        return new ArrayList<>(templates.keySet());
    }

    /**
     * Generates a portfolio PDF for a specific user using a specified template.
     *
     * @param user         The User entity for whom the portfolio is being generated.
     * @param templateName The name of the template to use (e.g., "modern").
     * @param visibility   Phase 8 (PRV-1): the visibility contract for content
     *                     selection — PUBLIC mirrors the public portfolio pages'
     *                     filters (guests and non-owner requesters), OWNER includes
     *                     the owner's own non-public content. Resolved by the
     *                     controller; never derived here.
     * @return A PdfFile record containing the byte content and suggested filename.
     */
    @Transactional(readOnly = true)
    public PdfFile generatePortfolioPdf(User user, String templateName, ExportVisibility visibility) {
        // Phase 0.19: the original three-argument signature is retained for
        // source compatibility (tests, callers); the cover letter in that
        // path is never substituted (no recipient context available).
        return generatePortfolioPdf(user, templateName, visibility, null, null);
    }

    /**
     * Generates a portfolio PDF for a specific user using a specified template.
     *
     * @param user         The User entity for whom the portfolio is being generated.
     * @param templateName The name of the template to use (e.g., "modern").
     * @param visibility   Phase 8 (PRV-1): the visibility contract for content
     *                     selection — PUBLIC mirrors the public portfolio pages'
     *                     filters (guests and non-owner requesters), OWNER includes
     *                     the owner's own non-public content. Resolved by the
     *                     controller; never derived here.
     * @param company      Phase 0.19: optional recipient for the cover letter's
     *                     {@code {{company}}} placeholders (only consulted when the
     *                     cover letter mode is IN_PDF). Null/blank leaves them.
     * @param role         Phase 0.19: optional recipient for the {@code {{role}}}
     *                     placeholders, same rules as {@code company}.
     * @return A PdfFile record containing the byte content and suggested filename.
     */
    @Transactional(readOnly = true)
    public PdfFile generatePortfolioPdf(User user, String templateName, ExportVisibility visibility,
            String company, String role) {
        return generate(user, visibility, null, company, role);
    }

    /**
     * Phase 1: preview/download overload carrying an owner-resolved
     * {@link PresentationContext}. The 2-argument visibility contract is
     * unchanged; PUBLIC exports IGNORE the context in the content service
     * (PRV-1). The context is only ever produced for the authenticated owner.
     */
    @Transactional(readOnly = true)
    public PdfFile generatePortfolioPdf(User user, ExportVisibility visibility, PresentationContext context) {
        return generate(user, visibility, context, null, null);
    }

    /** Phase 1: same overload with optional cover-letter recipient placeholders. */
    @Transactional(readOnly = true)
    public PdfFile generatePortfolioPdf(User user, String templateName, ExportVisibility visibility,
            PresentationContext context, String company, String role) {
        return generate(user, visibility, context, company, role);
    }

    private PdfFile generate(User user, ExportVisibility visibility, PresentationContext context,
            String company, String role) {
        // The user object passed in is detached. We must fetch a fresh, fully-initialized
        // user within this transaction to avoid LazyInitializationException on collections like 'userSettings'.
        User freshUser = userService.findBySlugWithAllPortfolioData(user.getSlug())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with slug: " + user.getSlug()));

        // The templateName parameter is now ignored in favor of settings.
        // This ensures the user's chosen default is always respected for their portfolio.
        String effectiveTemplateName = resolveTemplateName(freshUser);
        // Phase 1: a per-format presentation template override wins when the
        // owner configured one; an empty/missing value keeps the historical
        // per-user/global resolution (and therefore byte-identical output).
        if (context != null && context.pdfTemplateOverride() != null
                && !context.pdfTemplateOverride().isBlank()
                && templates.containsKey(context.pdfTemplateOverride().toLowerCase())) {
            effectiveTemplateName = context.pdfTemplateOverride().toLowerCase();
        }

        log.info("Starting PDF generation process for user '{}' with effective template: {}", freshUser.getSlug(), effectiveTemplateName);

        // Phase 8 (PRV-1): ALL content selection is delegated to the shared
        // ExportContentService - the requested visibility contract (PUBLIC =
        // exactly the public portfolio pages' filters; OWNER = the owner's
        // own hidden content) is enforced there, never here.
        // Keep the historical 2-argument call for every pre-Phase-1 caller;
        // only a real presentation context takes the new overload.
        PortfolioData portfolioData = context == null
                ? exportContentService.buildExportData(freshUser, visibility)
                : exportContentService.buildExportData(freshUser, visibility, context);

        log.info("Generating PDF for user: {}", freshUser.getEmail());

        // 2. Select the template
        PortfolioPdfTemplate template = templateFor(effectiveTemplateName);

        // 3. Generate the PDF.
        // Phase 0.12 (OpenPDF migration): page size, margins and page events
        // are document-open-time concerns in OpenPDF, so the service applies
        // the template's declarations here and hands the template an OPEN
        // document (the previous engine allowed mid-render margin/event
        // changes).
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        float[] margins = template.getMargins();
        Rectangle pageSize = template.getPageSize();
        Document document = new Document(pageSize, margins[0], margins[1], margins[2], margins[3]);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            PdfPageEventHelper pageEvent = template.getPageEvent();
            if (pageEvent != null) {
                writer.setPageEvent(pageEvent);
            }
            document.open();
            PdfContext ctx = new PdfContext();
            // Phase 0.26: the IN_PDF cover letter is the FIRST page of the
            // resume download (it was previously appended after the resume,
            // which made the "Inside resume PDF" toggle look inert). The
            // gate is the mode resolved by ExportContentService: for OWNER
            // exports that is the owner's own preference; for PUBLIC exports
            // it is the separate `export.coverletter.public` switch, OFF
            // unless the owner explicitly opted in (PRV-1).
            if (portfolioData.includeCoverLetter()) {
                // Phase 0.27: the letter adopts the SELECTED resume template's
                // identity (fonts, palette, letterhead treatment) instead of a
                // neutral one, so the download reads as one document family.
                // The layout stays a letter: letterhead, date, body - no resume
                // sections and no "Cover Letter" banner heading.
                //
                // A card-sized canvas cannot hold a letter (the card template is
                // a 3.5x2in legacy archive entry), so the letter is omitted
                // there rather than truncated to illegibility.
                if (pageSize.getWidth() < PageSize.A5.getWidth()
                        || pageSize.getHeight() < PageSize.A5.getHeight()) {
                    log.warn("Template '{}' uses a {}x{}pt page - too small for a cover "
                            + "letter; omitting the IN_PDF letter.", effectiveTemplateName,
                            pageSize.getWidth(), pageSize.getHeight());
                } else {
                    TemplateSupport.renderCoverLetter(document, template.coverLetterStyle(ctx),
                            portfolioData, company, role);
                    document.newPage();
                }
            }
            // Phase 1: non-default section order is dispatched through the
            // ordered template seam; the default path is the untouched legacy
            // call, so existing downloads stay byte-for-byte identical.
            if (context != null && !context.isDefault()) {
                template.generate(document, ctx, portfolioData, context.effectiveSectionOrder());
            } else {
                template.generate(document, ctx, portfolioData);
            }
        } catch (IOException | DocumentException e) {
            log.error("Failed to load fonts or other resources for PDF generation. Aborting.", e);
            throw new RuntimeException("Failed to generate PDF due to a resource loading issue.", e);
        } finally {
            document.close();
        }

        log.info("PDF generation complete. Final document size: {} bytes.", baos.size());
        String filename = String.format("%s%s-Resume-%s.pdf",
                freshUser.getFirstName(),
                freshUser.getLastName(),
                LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        );
        return new PdfFile(baos.toByteArray(), filename);
    }

    /**
     * Phase 0.19: generates the owner's standalone cover letter PDF, used by
     * the {@code /{slug}/cover-letter} owner-only download endpoint.
     *
     * <p>
     * PRV-1: the export data is ALWAYS built under
     * {@link ExportVisibility#OWNER} (only the authenticated owner can reach
     * the endpoint; the controller enforces this). The download exists only
     * when the owner's cover letter mode is {@code SEPARATE} AND they have
     * actually written text — any other state answers an indistinguishable
     * 404 so configuration is never enumerable.
     *
     * <p>
     * Rendered through the SAME {@link TemplateSupport#renderCoverLetter}
     * block as the resume-appended page, adopting the owner's SELECTED resume
     * template identity (fonts, palette, letterhead) on a standard A4 letter
     * canvas.
     *
     * @param user    the cover letter's owner (resolved identity; the
     *                controller already verified ownership).
     * @param company optional {@code {{company}}} replacement.
     * @param role    optional {@code {{role}}} replacement.
     * @return a PdfFile carrying the PDF bytes and a cover-letter filename.
     * @throws ResourceNotFoundException when the mode/text gate fails.
     */
    @Transactional(readOnly = true)
    public PdfFile generateCoverLetterPdf(User user, String company, String role) {
        User freshUser = userService.findBySlugWithAllPortfolioData(user.getSlug())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with slug: " + user.getSlug()));

        PortfolioData data = exportContentService.buildExportData(freshUser, ExportVisibility.OWNER);
        if (data.coverLetterMode() != CoverLetterExportMode.SEPARATE
                || data.coverLetterTemplate() == null || data.coverLetterTemplate().isBlank()) {
            throw new ResourceNotFoundException("No cover letter is available for this portfolio.");
        }

        log.info("Generating standalone cover letter PDF for user: {}", freshUser.getEmail());

        // Phase 0.27: the standalone letter uses the owner's selected resume
        // template identity, so both cover-letter outputs (page 1 of the resume
        // and the separate download) look the same. A letter is always A4; it
        // keeps the template's own side/top margins so the letterhead and body
        // align with that template's resume. A card-sized template falls back
        // to standard letter margins.
        PortfolioPdfTemplate template = templateFor(resolveTemplateName(freshUser));
        Rectangle templatePage = template.getPageSize();
        float[] margins = templatePage.getWidth() < PageSize.A5.getWidth()
                || templatePage.getHeight() < PageSize.A5.getHeight()
                        ? new float[] { 40, 40, 50, 40 }
                        : template.getMargins();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, margins[0], margins[1], margins[2], margins[3]);
        try {
            PdfWriter.getInstance(document, baos);
            document.open();
            TemplateSupport.renderCoverLetter(document,
                    template.coverLetterStyle(new PdfContext()), data, company, role);
        } catch (IOException | DocumentException e) {
            log.error("Failed to generate the cover letter PDF. Aborting.", e);
            throw new RuntimeException("Failed to generate the cover letter PDF due to a resource loading issue.", e);
        } finally {
            document.close();
        }

        String filename = String.format("%s%s-CoverLetter-%s.pdf",
                freshUser.getFirstName(),
                freshUser.getLastName(),
                LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        );
        return new PdfFile(baos.toByteArray(), filename);
    }

    /**
     * Resolves the template the owner selected for their portfolio: the
     * per-user {@code portfolio.pdf.template} setting first, then the global
     * defaults, then "modern". The retired "metro-dark" key aliases to its
     * print-safe replacement so old preferences keep working.
     *
     * <p>
     * Phase 0.27: shared by the resume download and the standalone cover
     * letter so both always use the same document family.
     */
    private String resolveTemplateName(User freshUser) {
        String effectiveTemplateName = freshUser.getUserSettings().stream()
                .filter(s -> "portfolio.pdf.template".equals(s.getName()))
                .map(UserSetting::getValue)
                .findFirst()
                .orElseGet(() -> settingRepository.findByName("DEFAULT_PDF_TEMPLATE")
                        .map(Setting::getValue)
                        .orElseGet(() -> settingRepository.findByName("portfolio.pdf.template")
                                .map(Setting::getValue)
                                .orElse("modern"))); // Final fallback if user and global settings are missing.

        // Phase 8 (8.2): backward compatibility — the retired "metro-dark"
        // key aliases to its print-safe replacement "metro-light" so existing
        // user preferences keep working instead of falling back to "modern".
        if ("metro-dark".equalsIgnoreCase(effectiveTemplateName)) {
            log.info("Legacy PDF template preference 'metro-dark' aliased to 'metro-light'.");
            return "metro-light";
        }
        return effectiveTemplateName;
    }

    /** The template instance for a resolved name, falling back to "modern". */
    private PortfolioPdfTemplate templateFor(String templateName) {
        PortfolioPdfTemplate template = templates.get(templateName.toLowerCase());
        if (template == null) {
            log.error("Effective PDF template '{}' not found. Defaulting to 'modern'.", templateName);
            return templates.get("modern");
        }
        return template;
    }

    /**
     * The context object holds resources for a single PDF generation, like fonts.
     * It's public so it can be accessed by templates in other packages.
     *
     * <p>
     * Phase 0.12 (OpenPDF migration): fonts are carried as {@link BaseFont}
     * programs; templates compose sized/styled {@link Font} objects from
     * them at render time (OpenPDF has no font object that can be re-scaled
     * per use, unlike the previous engine's font handles).
     */
    public static class PdfContext {
        public final BaseFont nameFont, headlineFont, sectionHeaderFont, itemTitleFont, itemSubtitleFont, bodyFont, dateFont, solidIconFont, brandsIconFont;

        public PdfContext() throws IOException, DocumentException {
            this.nameFont = baseFont(BaseFont.HELVETICA_BOLD);
            this.headlineFont = baseFont(BaseFont.HELVETICA_OBLIQUE);
            this.sectionHeaderFont = baseFont(BaseFont.HELVETICA_BOLD);
            this.itemTitleFont = baseFont(BaseFont.HELVETICA_BOLD);
            this.itemSubtitleFont = baseFont(BaseFont.HELVETICA_OBLIQUE);
            this.bodyFont = baseFont(BaseFont.HELVETICA);
            this.dateFont = baseFont(BaseFont.HELVETICA);
            this.solidIconFont = loadOptionalFontFromResource("fonts/Font Awesome 6 Free-Solid-900.otf");
            this.brandsIconFont = loadOptionalFontFromResource("fonts/Font Awesome 6 Brands-Regular-400.otf");
        }

        private static BaseFont baseFont(String standardName) throws DocumentException, IOException {
            return BaseFont.createFont(standardName, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
        }
    }

    public record PdfFile(byte[] content, String suggestedFilename) {
    }
}
