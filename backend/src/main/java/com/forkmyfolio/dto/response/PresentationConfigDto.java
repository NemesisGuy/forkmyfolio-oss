package com.forkmyfolio.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Phase 1 (multi-format profiles): the effective configuration for the
 * authenticated owner. Keyed by {@code WEBSITE/BRIEF/FULL} so the three
 * formats can be edited completely independently.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "PresentationConfigDto", description = "Effective per-format presentation configuration of the owner.")
public class PresentationConfigDto {

    private Map<String, FormatConfigDto> formats;
    private List<PresentationItemVisibilityDto> items;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "FormatConfigDto", description = "Section configuration for one format.")
    public static class FormatConfigDto {
        private List<PresentationSectionDto> sections;
        private String mode;
        private String pdfTemplate;
    }
}
