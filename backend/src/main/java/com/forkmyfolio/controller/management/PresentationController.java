package com.forkmyfolio.controller.management;

import com.forkmyfolio.advice.ApiResponseWrapper;
import com.forkmyfolio.advice.SkipApiResponseWrapper;
import com.forkmyfolio.dto.response.PresentationConfigDto;
import com.forkmyfolio.dto.update.UpdateItemVisibilityRequest;
import com.forkmyfolio.dto.update.UpdateSectionConfigRequest;
import com.forkmyfolio.exception.BadRequestException;
import com.forkmyfolio.mapper.PresentationMapper;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.enums.ExportVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;
import com.forkmyfolio.service.PresentationConfigService;
import com.forkmyfolio.service.UserService;
import com.forkmyfolio.service.impl.PdfGenerationService;
import com.forkmyfolio.service.pdf.PresentationContext;
import com.forkmyfolio.model.PresentationConfigData;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

/**
 * Phase 1 (multi-format profiles): OWNER-ONLY configuration and real preview.
 * Every method resolves the CURRENT authenticated principal first; the
 * service verifies ownership of every item mentioned in a write (IDOR guard).
 * DTO↔domain translation happens at this boundary (NAG-01 Rule 2).
 */
@RestController
@RequestMapping("/api/v1/me/presentation")
@Tag(name = "My Presentation", description = "Per-format presentation configuration and real PDF preview for the authenticated owner.")
@RequiredArgsConstructor
public class PresentationController {

    private final PresentationConfigService presentationConfigService;
    private final PresentationMapper presentationMapper;
    private final PdfGenerationService pdfGenerationService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "Get my effective presentation configuration")
    public ResponseEntity<ApiResponseWrapper<PresentationConfigDto>> getConfig() {
        User currentUser = userService.getCurrentAuthenticatedUser();
        return ResponseEntity.ok(new ApiResponseWrapper<>(
                presentationMapper.toDto(presentationConfigService.getConfig(currentUser))));
    }

    @PutMapping("/sections")
    @Operation(summary = "Update section inclusion/order (changed-only)")
    public ResponseEntity<ApiResponseWrapper<PresentationConfigDto>> updateSections(
            @Valid @RequestBody List<UpdateSectionConfigRequest> requests) {
        User currentUser = userService.getCurrentAuthenticatedUser();
        PresentationConfigData updated = presentationConfigService.updateSections(
                currentUser, presentationMapper.toSectionCommands(requests));
        return ResponseEntity.ok(new ApiResponseWrapper<>(presentationMapper.toDto(updated)));
    }

    @PutMapping("/items")
    @Operation(summary = "Update per-item tri-state visibility (changed-only, owner-verified)")
    public ResponseEntity<ApiResponseWrapper<PresentationConfigDto>> updateItems(
            @Valid @RequestBody List<UpdateItemVisibilityRequest> requests) {
        User currentUser = userService.getCurrentAuthenticatedUser();
        PresentationConfigData updated = presentationConfigService.updateItems(
                currentUser, presentationMapper.toItemCommands(requests));
        return ResponseEntity.ok(new ApiResponseWrapper<>(presentationMapper.toDto(updated)));
    }

    /** Real BRIEF preview of the SAVED configuration (no query parameter). */
    @GetMapping(value = "/preview/brief", produces = MediaType.APPLICATION_PDF_VALUE)
    @SkipApiResponseWrapper
    @Operation(summary = "Preview the saved BRIEF format (real generated PDF, never cached)")
    public ResponseEntity<byte[]> previewBrief() {
        return preview(PresentationFormat.BRIEF, null);
    }

    /** Real FULL preview of the SAVED configuration (no query parameter). */
    @GetMapping(value = "/preview/full", produces = MediaType.APPLICATION_PDF_VALUE)
    @SkipApiResponseWrapper
    @Operation(summary = "Preview the saved FULL format (real generated PDF, never cached)")
    public ResponseEntity<byte[]> previewFull() {
        return preview(PresentationFormat.FULL, null);
    }

    /**
     * DRAFT preview: the submitted config is overlaid on the saved one for
     * this format and fed to the SAME generator. Nothing is persisted, so the
     * draft can never leak into a real export or a public response.
     */
    @PostMapping(value = "/preview/{format}", produces = MediaType.APPLICATION_PDF_VALUE)
    @SkipApiResponseWrapper
    @Operation(summary = "Preview an unsaved draft configuration (real generated PDF, never cached)")
    public ResponseEntity<byte[]> previewDraft(
            @PathVariable String format,
            @Valid @RequestBody PresentationConfigDto draft) {
        return preview(strictFormat(format), presentationMapper.toDomain(draft));
    }

    private static PresentationFormat strictFormat(String raw) {
        if (raw == null) {
            throw new BadRequestException("Invalid presentation format.");
        }
        try {
            return PresentationFormat.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new BadRequestException("Invalid presentation format.");
        }
    }

    private ResponseEntity<byte[]> preview(PresentationFormat format, PresentationConfigData draft) {
        User currentUser = userService.getCurrentAuthenticatedUser();
        PresentationContext context = draft == null
                ? presentationConfigService.resolve(currentUser, format)
                : presentationConfigService.resolveDraft(currentUser, format, draft);
        PdfGenerationService.PdfFile pdf = pdfGenerationService.generatePortfolioPdf(
                currentUser, ExportVisibility.OWNER, context);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setCacheControl("no-store");
        headers.setContentDisposition(ContentDisposition.inline()
                .filename("presentation-" + format.name().toLowerCase() + "-preview.pdf").build());
        return ResponseEntity.ok()
                .headers(headers)
                .contentLength(pdf.content().length)
                .body(pdf.content());
    }
}
