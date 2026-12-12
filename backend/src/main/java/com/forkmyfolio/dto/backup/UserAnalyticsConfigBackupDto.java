package com.forkmyfolio.dto.backup;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.forkmyfolio.model.enums.AnalyticsOwnerMode;
import com.forkmyfolio.model.enums.AnalyticsProviderType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Backup representation of the per-user analytics provider configuration.
 * The provider API key rides along exactly as stored (AES-256-GCM cipher
 * text) — restoring with a rotated {@code ANALYTICS_ENCRYPTION_KEY} cannot
 * decrypt it (pre-existing documented behaviour).
 * Added in the audit hill climb (KNOWN_ISSUES §27). Absent in legacy files —
 * restore then leaves the current config untouched.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "UserAnalyticsConfigBackupDto", description = "Per-user analytics configuration for backup/restore.")
public class UserAnalyticsConfigBackupDto {

    private UUID uuid;
    private AnalyticsOwnerMode mode;
    private AnalyticsProviderType provider;
    private boolean trackingEnabled;
    private boolean reportingEnabled;
    private String umamiBaseUrl;
    private String umamiWebsiteName;
    private String umamiWebsiteId;
    private String umamiScriptPath;
    private String umamiRecorderPath;
    private String ga4MeasurementId;
    private boolean recorderEnabled;
    private String umamiApiKeyCipher;
    private String umamiApiKeyLast4;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
