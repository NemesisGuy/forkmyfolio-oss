package com.forkmyfolio.dto.backup;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.forkmyfolio.model.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Backup representation of one platform announcement (system backups only).
 * Per-user read receipts are intentionally NOT carried: after a system
 * restore, announcements simply appear unread again (documented behaviour,
 * KNOWN_ISSUES §27). Added in the audit hill climb.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "AnnouncementBackupDto", description = "Announcement for system backup/restore.")
public class AnnouncementBackupDto {

    private UUID uuid;
    private String title;
    private String message;
    private Role targetRole;
    private LocalDateTime createdAt;
    /** Sender identity for re-attachment after users are recreated (uuid preferred, email fallback). */
    private UUID senderUuid;
    private String senderEmail;
}
