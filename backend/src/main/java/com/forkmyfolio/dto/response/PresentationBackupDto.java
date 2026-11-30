package com.forkmyfolio.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Phase 1 (multi-format profiles): additive, OPTIONAL presentation block in a
 * portfolio backup. Older backups have no block (null) and restore cleanly;
 * the backup format version range is deliberately unchanged.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "PresentationBackupDto", description = "Optional presentation configuration block in a backup.")
public class PresentationBackupDto {

    private List<PresentationSectionDto> sections;
    private List<PresentationItemVisibilityDto> items;
}
