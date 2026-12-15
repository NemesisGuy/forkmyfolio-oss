package com.forkmyfolio.dto.backup;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.forkmyfolio.model.enums.NoteCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/** Backup representation of one job-application note. See {@link JobApplicationBackupDto}. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "JobApplicationNoteBackupDto", description = "Job application note for backup/restore.")
public class JobApplicationNoteBackupDto {

    private UUID uuid;
    private String content;
    private LocalDateTime createdAt;
    /** §27d note category. Absent in pre-§27d backups → GENERAL on restore. */
    private NoteCategory category;
}
