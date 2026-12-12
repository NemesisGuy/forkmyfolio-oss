package com.forkmyfolio.dto.response;


import com.fasterxml.jackson.annotation.JsonInclude;
import com.forkmyfolio.dto.backup.ContactMessageBackupDto;
import com.forkmyfolio.dto.backup.GuestPassBackupDto;
import com.forkmyfolio.dto.backup.JobApplicationBackupDto;
import com.forkmyfolio.dto.backup.UserAnalyticsConfigBackupDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A comprehensive DTO that aggregates all of a user's portfolio data for backup and export purposes.
 */
@Data
@NoArgsConstructor
@Schema(name = "PortfolioBackupDto", description = "A complete backup of all portfolio data.")
public class PortfolioBackupDto {

    @Schema(description = "The main portfolio profile information.")
    private PortfolioProfileDto profile;

    @Schema(description = "A list of all projects in the portfolio.")
    private List<ProjectDto> projects;

    @Schema(description = "A list of all skills.")
    private List<UserSkillDto> skills;
    @Schema(description = "A list of all work experience entries.")
    private List<ExperienceDto> experiences;

    @Schema(description = "A list of all testimonials.")
    private List<TestimonialDto> testimonials;

    @Schema(description = "A list of all qualifications (education, certifications).")
    private List<QualificationDto> qualifications;

    /**
     * Phase 10 (Workstream 4): the user's per-user setting overrides
     * (section visibility etc.). Optional — older backup files predate this
     * field and restore cleanly with settings left untouched/absent.
     */
    @Schema(description = "The user's per-user setting overrides (e.g. section visibility). Absent in legacy backups.")
    private List<UserSettingDto> settings;

    /**
     * Phase 1: additive per-format presentation configuration. Absent in
     * legacy backups (null) — the backup format version range is unchanged.
     */
    @Schema(description = "Optional per-format presentation configuration. Absent in legacy backups.")
    private PresentationBackupDto presentation;

    /**
     * K2 (§26b): lightweight additional projects. Optional — absent (null)
     * in legacy backups; restore leaves current rows untouched then.
     */
    @Schema(description = "Optional additional projects. Absent in legacy backups.")
    private List<AdditionalProjectDto> additionalProjects;

    /**
     * Audit hill climb (KNOWN_ISSUES §27): job applications (with notes),
     * inbox contact messages, guest passes and the analytics config.
     * Absent (null) in legacy backups — restore leaves current rows untouched.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Optional job applications with notes. Absent in legacy backups.")
    private List<JobApplicationBackupDto> jobApplications;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Optional contact messages. Absent in legacy backups.")
    private List<ContactMessageBackupDto> contactMessages;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Optional guest passes. Absent in legacy backups.")
    private List<GuestPassBackupDto> guestPasses;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Optional analytics configuration. Absent in legacy backups.")
    private UserAnalyticsConfigBackupDto userAnalyticsConfig;
}