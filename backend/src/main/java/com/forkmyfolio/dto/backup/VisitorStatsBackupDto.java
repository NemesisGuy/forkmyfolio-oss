package com.forkmyfolio.dto.backup;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.forkmyfolio.model.enums.VisitorStatType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Backup representation of one visitor-statistics counter row (system
 * backups only). Added in the audit hill climb (KNOWN_ISSUES §27).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "VisitorStatsBackupDto", description = "Visitor statistics counter for system backup/restore.")
public class VisitorStatsBackupDto {

    private VisitorStatType type;
    private String refId;
    private long count;
    private Instant updatedAt;
}
