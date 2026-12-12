package com.forkmyfolio.dto.backup;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.forkmyfolio.model.enums.MessagePriority;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Backup representation of one contact message in the owner's inbox.
 * Added in the audit hill climb (KNOWN_ISSUES §27). Absent (null list) in
 * legacy files — restore then leaves current messages untouched.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "ContactMessageBackupDto", description = "Contact message for backup/restore.")
public class ContactMessageBackupDto {

    private UUID uuid;
    private String name;
    private String email;
    private String message;
    private LocalDateTime createdAt;
    private boolean read;
    private MessagePriority priority;
    private boolean replied;
    private boolean archived;
}
