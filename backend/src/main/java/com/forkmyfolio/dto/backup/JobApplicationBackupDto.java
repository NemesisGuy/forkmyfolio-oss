package com.forkmyfolio.dto.backup;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.forkmyfolio.model.enums.ApplicationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Backup representation of one job application (with its notes).
 * Added in the audit hill climb (KNOWN_ISSUES §27): job applications were
 * wiped by system restore but never carried in backups. Absent (null list)
 * in legacy files — restore then leaves current rows untouched.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "JobApplicationBackupDto", description = "Job application for backup/restore.")
public class JobApplicationBackupDto {

    private UUID uuid;
    private String jobTitle;
    private String companyName;
    private String jobLocation;
    private String jobType;
    private String applicationUrl;
    private String resumeVersion;
    private String jobDescription;
    private String workArrangement;
    private LocalDate discoveredAt;
    private LocalDate deadlineAt;
    private LocalDate followUpAt;
    private LocalDateTime interviewAt;
    private LocalDate assessmentAt;
    private String recruiterName;
    private String recruiterEmail;
    private String contactDetails;
    private String salaryRange;
    private String salaryCurrency;
    private String salaryPeriod;
    private ApplicationStatus status;
    private LocalDateTime statusUpdatedAt;
    private LocalDateTime appliedAt;
    private boolean visible;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<JobApplicationNoteBackupDto> notes;
}
