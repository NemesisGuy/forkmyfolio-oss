package com.forkmyfolio.dto.backup;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Backup representation of one guest pass.
 *
 * <p>SECURITY: the token is stored (and therefore backed up) in plaintext —
 * the same value the guest link carries. Backup files already contain
 * password hashes, so treat backup files as secrets (unchanged guidance).
 * Carrying the token means existing guest links keep working after restore.
 * Added in the audit hill climb (KNOWN_ISSUES §27). Absent (null list) in
 * legacy files — restore then leaves current passes untouched.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "GuestPassBackupDto", description = "Guest pass for backup/restore.")
public class GuestPassBackupDto {

    private UUID uuid;
    private String token;
    private String label;
    private Instant expiresAt;
    private Instant createdAt;
    private Instant updatedAt;
}
