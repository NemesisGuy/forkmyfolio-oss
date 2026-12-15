package com.forkmyfolio.mapper;

import com.forkmyfolio.dto.backup.*;
import com.forkmyfolio.dto.backup.BackupMetaDto;
import com.forkmyfolio.dto.backup.SkillBackupDto;
import com.forkmyfolio.dto.backup.UserBackupDto;
import com.forkmyfolio.dto.response.*;
import com.forkmyfolio.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Mapper for converting between Backup/Restore DTOs and their domain-level
 * containers.
 * This ensures the service layer remains DTO-free (Rule 2: DBR).
 */
@Component
@RequiredArgsConstructor
public class BackupMapper {

    private final UserMapper userMapper;
    private final PortfolioProfileMapper portfolioProfileMapper;
    private final ProjectMapper projectMapper;
    private final UserSkillMapper userSkillMapper;
    private final ExperienceMapper experienceMapper;
    private final TestimonialMapper testimonialMapper;
    private final QualificationMapper qualificationMapper;
    private final AdditionalProjectMapper additionalProjectMapper;

    /**
     * Converts a PortfolioBackupDto to a PortfolioBackup domain container.
     */
    public PortfolioBackup toDomain(PortfolioBackupDto dto, User user) {
        if (dto == null) {
            return null;
        }

        PortfolioBackup domain = new PortfolioBackup();

        if (dto.getProfile() != null) {
            domain.setProfile(portfolioProfileMapper.toEntityFromDto(dto.getProfile(), user));
        }

        if (dto.getSkills() != null) {
            domain.setSkills(dto.getSkills().stream()
                    .map(userSkillMapper::toEntity)
                    .collect(Collectors.toList()));
        }

        if (dto.getProjects() != null) {
            domain.setProjects(dto.getProjects().stream()
                    .map(pDto -> projectMapper.toEntityFromDto(pDto, user))
                    .collect(Collectors.toList()));
        }

        if (dto.getExperiences() != null) {
            domain.setExperiences(dto.getExperiences().stream()
                    .map(eDto -> experienceMapper.toEntityFromDto(eDto, user))
                    .collect(Collectors.toList()));
        }

        if (dto.getQualifications() != null) {
            domain.setQualifications(dto.getQualifications().stream()
                    .map(qDto -> qualificationMapper.toEntityFromDto(qDto, user))
                    .collect(Collectors.toList()));
        }

        if (dto.getTestimonials() != null) {
            domain.setTestimonials(dto.getTestimonials().stream()
                    .map(tDto -> testimonialMapper.toEntityFromDto(tDto, user))
                    .collect(Collectors.toList()));
        }

        // Phase 10 (Workstream 4): per-user setting overrides. The owning user
        // is attached later by the restore service (it owns the lifecycle).
        // Only name/value are meaningful here; uuid/description stay null.
        if (dto.getSettings() != null) {
            domain.setSettings(dto.getSettings().stream()
                    .filter(Objects::nonNull)
                    .filter(sDto -> sDto.getName() != null && !sDto.getName().isBlank())
                    .map(sDto -> {
                        UserSetting setting = new UserSetting();
                        setting.setName(sDto.getName());
                        setting.setValue(sDto.getValue());
                        return setting;
                    })
                    .collect(Collectors.toList()));
        }

        // Phase 1: optional presentation block. Legacy backups have none —
        // the null is preserved so restore leaves current config intact.
        domain.setPresentation(toPresentationDomain(dto.getPresentation()));

        // K2: additional projects. Legacy backups carry no block (null) —
        // preserved as null so restore leaves current rows untouched.
        if (dto.getAdditionalProjects() != null) {
            domain.setAdditionalProjects(dto.getAdditionalProjects().stream()
                    .filter(Objects::nonNull)
                    .map(apDto -> additionalProjectMapper.toEntityFromDto(apDto, user))
                    .collect(Collectors.toList()));
        }

        // Audit hill climb (§27): extended domains. Null (legacy/absent) is
        // preserved as null so restore leaves current rows untouched.
        if (dto.getJobApplications() != null) {
            domain.setJobApplications(dto.getJobApplications().stream()
                    .filter(Objects::nonNull)
                    .map(jDto -> toJobApplicationDomain(jDto, user))
                    .collect(Collectors.toList()));
        }
        if (dto.getContactMessages() != null) {
            domain.setContactMessages(dto.getContactMessages().stream()
                    .filter(Objects::nonNull)
                    .map(cDto -> toContactMessageDomain(cDto, user))
                    .collect(Collectors.toList()));
        }
        if (dto.getGuestPasses() != null) {
            domain.setGuestPasses(dto.getGuestPasses().stream()
                    .filter(Objects::nonNull)
                    .map(gDto -> toGuestPassDomain(gDto, user))
                    .collect(Collectors.toList()));
        }
        if (dto.getUserAnalyticsConfig() != null) {
            domain.setUserAnalyticsConfig(toUserAnalyticsConfigDomain(dto.getUserAnalyticsConfig(), user));
        }

        return domain;
    }

    private PresentationBackup toPresentationDomain(PresentationBackupDto dto) {
        if (dto == null) {
            return null;
        }
        List<PresentationSectionConfig> sections = dto.getSections() == null
                ? null
                : dto.getSections().stream()
                        .filter(Objects::nonNull)
                        .map(s -> {
                            PresentationSectionConfig entity = new PresentationSectionConfig();
                            entity.setFormat(s.getFormat());
                            entity.setSectionKey(s.getSectionKey());
                            entity.setInclusion(s.getIncluded() == null || s.getIncluded()
                                    ? "INCLUDE" : "EXCLUDE");
                            entity.setSortOrder(s.getSortOrder() == null ? 0 : s.getSortOrder());
                            return entity;
                        })
                        .collect(Collectors.toList());
        List<PresentationItemVisibility> items = dto.getItems() == null
                ? null
                : dto.getItems().stream()
                        .filter(Objects::nonNull)
                        .map(i -> {
                            PresentationItemVisibility entity = new PresentationItemVisibility();
                            entity.setItemType(i.getItemType());
                            entity.setItemUuid(i.getItemUuid());
                            entity.setWebsiteVisibility(i.getWebsite());
                            entity.setBriefVisibility(i.getBrief());
                            entity.setFullVisibility(i.getFull());
                            return entity;
                        })
                        .collect(Collectors.toList());
        return new PresentationBackup(sections, items);
    }

    private PresentationBackupDto toPresentationDto(PresentationBackup domain) {
        if (domain == null) {
            return null;
        }
        List<PresentationSectionDto> sections = domain.getSections() == null
                ? null
                : domain.getSections().stream()
                        .filter(Objects::nonNull)
                        .map(s -> new PresentationSectionDto(s.getFormat(), s.getSectionKey(),
                                !"EXCLUDE".equalsIgnoreCase(s.getInclusion()), s.getSortOrder()))
                        .collect(Collectors.toList());
        List<PresentationItemVisibilityDto> items = domain.getItems() == null
                ? null
                : domain.getItems().stream()
                        .filter(Objects::nonNull)
                        .map(i -> new PresentationItemVisibilityDto(i.getItemType(), i.getItemUuid(), null, null,
                                i.getWebsiteVisibility(), i.getBriefVisibility(), i.getFullVisibility()))
                        .collect(Collectors.toList());
        return new PresentationBackupDto(sections, items);
    }

    /**
     * Converts a PortfolioBackup domain container to a PortfolioBackupDto.
     */
    public PortfolioBackupDto toDto(PortfolioBackup domain) {
        if (domain == null) {
            return null;
        }

        PortfolioBackupDto dto = new PortfolioBackupDto();

        // Create the lookup map that several mappers need for building complete DTOs
        Map<UUID, UserSkill> userSkillLookup = Optional.ofNullable(domain.getSkills())
                .orElse(Collections.emptyList())
                .stream()
                .filter(us -> us.getSkill() != null && us.getSkill().getUuid() != null)
                .collect(Collectors.toMap(
                        us -> us.getSkill().getUuid(),
                        us -> us,
                        (existing, replacement) -> existing));

        if (domain.getProfile() != null) {
            dto.setProfile(portfolioProfileMapper.toDto(domain.getProfile()));
        }

        if (domain.getProjects() != null) {
            dto.setProjects(domain.getProjects().stream()
                    .map(p -> projectMapper.toDto(p, userSkillLookup))
                    .collect(Collectors.toList()));
        }

        if (domain.getSkills() != null) {
            dto.setSkills(userSkillMapper.toDtoList(domain.getSkills()));
        }

        if (domain.getExperiences() != null) {
            dto.setExperiences(domain.getExperiences().stream()
                    .map(e -> experienceMapper.toDto(e, userSkillLookup))
                    .collect(Collectors.toList()));
        }

        if (domain.getTestimonials() != null) {
            dto.setTestimonials(domain.getTestimonials().stream()
                    .map(testimonialMapper::toDto)
                    .collect(Collectors.toList()));
        }

        if (domain.getQualifications() != null) {
            dto.setQualifications(domain.getQualifications().stream()
                    .map(qualificationMapper::toDto)
                    .collect(Collectors.toList()));
        }

        // Phase 10 (Workstream 4): per-user setting overrides.
        if (domain.getSettings() != null) {
            dto.setSettings(domain.getSettings().stream()
                    .filter(Objects::nonNull)
                    .map(setting -> new UserSettingDto(null, setting.getName(), setting.getValue(), null))
                    .collect(Collectors.toList()));
        }

        // Phase 1: optional presentation block.
        dto.setPresentation(toPresentationDto(domain.getPresentation()));

        // K2: additional projects (null stays absent for legacy-shaped domains).
        if (domain.getAdditionalProjects() != null) {
            dto.setAdditionalProjects(domain.getAdditionalProjects().stream()
                    .filter(Objects::nonNull)
                    .map(additionalProjectMapper::toDto)
                    .collect(Collectors.toList()));
        }

        // Audit hill climb (§27): extended domains (null stays absent).
        if (domain.getJobApplications() != null) {
            dto.setJobApplications(domain.getJobApplications().stream()
                    .filter(Objects::nonNull)
                    .map(this::toJobApplicationBackupDto)
                    .collect(Collectors.toList()));
        }
        if (domain.getContactMessages() != null) {
            dto.setContactMessages(domain.getContactMessages().stream()
                    .filter(Objects::nonNull)
                    .map(this::toContactMessageBackupDto)
                    .collect(Collectors.toList()));
        }
        if (domain.getGuestPasses() != null) {
            dto.setGuestPasses(domain.getGuestPasses().stream()
                    .filter(Objects::nonNull)
                    .map(this::toGuestPassBackupDto)
                    .collect(Collectors.toList()));
        }
        if (domain.getUserAnalyticsConfig() != null) {
            dto.setUserAnalyticsConfig(toUserAnalyticsConfigBackupDto(domain.getUserAnalyticsConfig()));
        }

        return dto;
    }

    /**
     * Converts a UserFullBackupDto to a UserFullBackup domain container.
     */
    public UserFullBackup toDomain(UserFullBackupDto dto) {
        if (dto == null) {
            return null;
        }
        User user = userMapper.toEntityFromBackup(dto.getUser());
        PortfolioBackup portfolio = toDomain(dto.getPortfolio(), user);
        return new UserFullBackup(user, portfolio);
    }

    /**
     * Converts a list of UserFullBackupDto to a list of UserFullBackup domain
     * containers.
     */
    public List<UserFullBackup> toDomainList(List<UserFullBackupDto> dtoList) {
        if (dtoList == null) {
            return Collections.emptyList();
        }
        return dtoList.stream().map(this::toDomain).collect(Collectors.toList());
    }

    /**
     * Converts a UserFullBackup domain container to a UserFullBackupDto.
     */
    public UserFullBackupDto toDto(UserFullBackup domain) {
        if (domain == null) {
            return null;
        }
        return new UserFullBackupDto(
                userMapper.toBackupDto(domain.getUser()),
                toDto(domain.getPortfolio()));
    }

    /**
     * Converts a list of UserFullBackup domain containers to a list of
     * UserFullBackupDto.
     */
    public List<UserFullBackupDto> toDtoList(List<UserFullBackup> domainList) {
        if (domainList == null) {
            return Collections.emptyList();
        }
        return domainList.stream().map(this::toDto).collect(Collectors.toList());
    }

    /**
     * Converts a backup metadata DTO to a domain object.
     */
    public BackupMetadata toDomain(BackupMetaDto dto) {
        if (dto == null) {
            return null;
        }

        BackupMetadata.Compatibility compatibility = null;
        if (dto.getCompatibility() != null) {
            compatibility = BackupMetadata.Compatibility.builder()
                    .minSupportedVersion(dto.getCompatibility().getMinSupportedVersion())
                    .maxSupportedVersion(dto.getCompatibility().getMaxSupportedVersion())
                    .build();
        }

        return BackupMetadata.builder()
                .version(dto.getVersion())
                .exportedAt(dto.getExportedAt())
                .type(dto.getType())
                .compatibility(compatibility)
                .exportedBy(dto.getExportedBy())
                .system(dto.getSystem())
                .build();
    }

    /**
     * Converts a backup metadata domain object to a DTO.
     */
    public BackupMetaDto toDto(BackupMetadata domain) {
        if (domain == null) {
            return null;
        }

        BackupMetaDto.Compatibility compatibility = null;
        if (domain.getCompatibility() != null) {
            compatibility = BackupMetaDto.Compatibility.builder()
                    .minSupportedVersion(domain.getCompatibility().getMinSupportedVersion())
                    .maxSupportedVersion(domain.getCompatibility().getMaxSupportedVersion())
                    .build();
        }

        return BackupMetaDto.builder()
                .version(domain.getVersion())
                .exportedAt(domain.getExportedAt())
                .type(domain.getType())
                .compatibility(compatibility)
                .exportedBy(domain.getExportedBy())
                .system(domain.getSystem())
                .build();
    }

    // ------------------------------------------------------------------
    // Global skills catalogue (KNOWN_ISSUES §10)
    // ------------------------------------------------------------------

    /**
     * Converts a global catalogue {@link Skill} to its backup DTO. All
     * catalogue-owned fields ride along — including the admin
     * {@code visible} override, which no seed file can reconstruct.
     */
    public SkillBackupDto toSkillBackupDto(Skill skill) {
        if (skill == null) {
            return null;
        }
        SkillBackupDto dto = new SkillBackupDto();
        dto.setUuid(skill.getUuid());
        dto.setName(skill.getName());
        dto.setCategory(skill.getCategory());
        dto.setIcon(skill.getIcon());
        dto.setDescription(skill.getDescription());
        dto.setVisible(skill.isVisible());
        dto.setLevel(skill.getLevel());
        return dto;
    }

    public List<SkillBackupDto> toSkillBackupDtoList(List<Skill> skills) {
        if (skills == null) {
            return Collections.emptyList();
        }
        return skills.stream().filter(Objects::nonNull).map(this::toSkillBackupDto).collect(Collectors.toList());
    }

    /**
     * Converts a backup DTO back to a catalogue {@link Skill}. The original
     * {@code uuid} is preserved (identity across restore); the entity id is
     * left null so persistence assigns a fresh one.
     */
    public Skill toSkillDomain(SkillBackupDto dto) {
        if (dto == null) {
            return null;
        }
        Skill skill = new Skill();
        skill.setUuid(dto.getUuid());
        skill.setName(dto.getName());
        skill.setCategory(dto.getCategory());
        skill.setIcon(dto.getIcon());
        skill.setDescription(dto.getDescription());
        skill.setVisible(dto.isVisible());
        skill.setLevel(dto.getLevel());
        return skill;
    }

    /**
     * Maps the optional {@code skills} array of a system backup file.
     * Legacy files have no such array ({@code null}) and map to an empty
     * list — restore then skips the catalogue step entirely.
     */
    public List<Skill> toSkillDomainList(List<SkillBackupDto> dtos) {
        if (dtos == null) {
            return Collections.emptyList();
        }
        return dtos.stream().filter(Objects::nonNull).map(this::toSkillDomain).collect(Collectors.toList());
    }

    // ------------------------------------------------------------------
    // Extended domains (audit hill climb, KNOWN_ISSUES §27)
    // ------------------------------------------------------------------

    public JobApplicationBackupDto toJobApplicationBackupDto(JobApplication app) {
        if (app == null) {
            return null;
        }
        List<JobApplicationNoteBackupDto> notes = app.getNotes() == null
                ? null
                : app.getNotes().stream().filter(Objects::nonNull)
                        .map(n -> JobApplicationNoteBackupDto.builder()
                                .uuid(n.getUuid()).content(n.getContent()).createdAt(n.getCreatedAt())
                                .category(n.getCategory()).build())
                        .collect(Collectors.toList());
        return JobApplicationBackupDto.builder()
                .uuid(app.getUuid()).jobTitle(app.getJobTitle()).companyName(app.getCompanyName())
                .jobLocation(app.getJobLocation()).jobType(app.getJobType())
                .applicationUrl(app.getApplicationUrl()).resumeVersion(app.getResumeVersion())
                .jobDescription(app.getJobDescription()).workArrangement(app.getWorkArrangement())
                .discoveredAt(app.getDiscoveredAt()).deadlineAt(app.getDeadlineAt())
                .followUpAt(app.getFollowUpAt()).interviewAt(app.getInterviewAt())
                .assessmentAt(app.getAssessmentAt()).recruiterName(app.getRecruiterName())
                .recruiterEmail(app.getRecruiterEmail()).contactDetails(app.getContactDetails())
                .salaryRange(app.getSalaryRange()).salaryCurrency(app.getSalaryCurrency())
                .salaryPeriod(app.getSalaryPeriod()).status(app.getStatus())
                .statusUpdatedAt(app.getStatusUpdatedAt()).appliedAt(app.getAppliedAt())
                .visible(app.isVisible()).createdAt(app.getCreatedAt()).updatedAt(app.getUpdatedAt())
                .notes(notes)
                .build();
    }

    public JobApplication toJobApplicationDomain(JobApplicationBackupDto dto, User user) {
        if (dto == null) {
            return null;
        }
        JobApplication app = new JobApplication();
        app.setUuid(dto.getUuid());
        app.setOwner(user);
        app.setJobTitle(dto.getJobTitle());
        app.setCompanyName(dto.getCompanyName());
        app.setJobLocation(dto.getJobLocation());
        app.setJobType(dto.getJobType());
        app.setApplicationUrl(dto.getApplicationUrl());
        app.setResumeVersion(dto.getResumeVersion());
        app.setJobDescription(dto.getJobDescription());
        app.setWorkArrangement(dto.getWorkArrangement());
        app.setDiscoveredAt(dto.getDiscoveredAt());
        app.setDeadlineAt(dto.getDeadlineAt());
        app.setFollowUpAt(dto.getFollowUpAt());
        app.setInterviewAt(dto.getInterviewAt());
        app.setAssessmentAt(dto.getAssessmentAt());
        app.setRecruiterName(dto.getRecruiterName());
        app.setRecruiterEmail(dto.getRecruiterEmail());
        app.setContactDetails(dto.getContactDetails());
        app.setSalaryRange(dto.getSalaryRange());
        app.setSalaryCurrency(dto.getSalaryCurrency());
        app.setSalaryPeriod(dto.getSalaryPeriod());
        app.setStatus(dto.getStatus());
        app.setStatusUpdatedAt(dto.getStatusUpdatedAt());
        app.setAppliedAt(dto.getAppliedAt());
        app.setVisible(dto.isVisible());
        if (dto.getNotes() != null) {
            app.setNotes(dto.getNotes().stream().filter(Objects::nonNull).map(nDto -> {
                JobApplicationNote note = new JobApplicationNote();
                note.setUuid(nDto.getUuid());
                note.setContent(nDto.getContent());
                note.setCreatedAt(nDto.getCreatedAt());
                note.setCategory(nDto.getCategory() != null
                        ? nDto.getCategory() : com.forkmyfolio.model.enums.NoteCategory.GENERAL);
                note.setJobApplication(app);
                return note;
            }).collect(Collectors.toList()));
        }
        return app;
    }

    public ContactMessageBackupDto toContactMessageBackupDto(ContactMessage msg) {
        if (msg == null) {
            return null;
        }
        return ContactMessageBackupDto.builder()
                .uuid(msg.getUuid()).name(msg.getName()).email(msg.getEmail()).message(msg.getMessage())
                .createdAt(msg.getCreatedAt()).read(msg.isRead()).priority(msg.getPriority())
                .replied(msg.isReplied()).archived(msg.isArchived())
                .build();
    }

    public ContactMessage toContactMessageDomain(ContactMessageBackupDto dto, User user) {
        if (dto == null) {
            return null;
        }
        ContactMessage msg = new ContactMessage();
        msg.setUuid(dto.getUuid());
        msg.setUser(user);
        msg.setName(dto.getName());
        msg.setEmail(dto.getEmail());
        msg.setMessage(dto.getMessage());
        msg.setCreatedAt(dto.getCreatedAt());
        msg.setRead(dto.isRead());
        if (dto.getPriority() != null) {
            msg.setPriority(dto.getPriority());
        }
        msg.setReplied(dto.isReplied());
        msg.setArchived(dto.isArchived());
        return msg;
    }

    public GuestPassBackupDto toGuestPassBackupDto(GuestPass pass) {
        if (pass == null) {
            return null;
        }
        return GuestPassBackupDto.builder()
                .uuid(pass.getUuid()).token(pass.getToken()).label(pass.getLabel())
                .expiresAt(pass.getExpiresAt()).createdAt(pass.getCreatedAt()).updatedAt(pass.getUpdatedAt())
                .build();
    }

    public GuestPass toGuestPassDomain(GuestPassBackupDto dto, User user) {
        if (dto == null) {
            return null;
        }
        GuestPass pass = new GuestPass();
        pass.setUuid(dto.getUuid());
        pass.setOwner(user);
        pass.setToken(dto.getToken());
        pass.setLabel(dto.getLabel());
        pass.setExpiresAt(dto.getExpiresAt());
        pass.setCreatedAt(dto.getCreatedAt());
        pass.setUpdatedAt(dto.getUpdatedAt());
        return pass;
    }

    public UserAnalyticsConfigBackupDto toUserAnalyticsConfigBackupDto(UserAnalyticsConfig cfg) {
        if (cfg == null) {
            return null;
        }
        return UserAnalyticsConfigBackupDto.builder()
                .uuid(cfg.getUuid()).mode(cfg.getMode()).provider(cfg.getProvider())
                .trackingEnabled(cfg.isTrackingEnabled()).reportingEnabled(cfg.isReportingEnabled())
                .umamiBaseUrl(cfg.getUmamiBaseUrl()).umamiWebsiteName(cfg.getUmamiWebsiteName())
                .umamiWebsiteId(cfg.getUmamiWebsiteId()).umamiScriptPath(cfg.getUmamiScriptPath())
                .umamiRecorderPath(cfg.getUmamiRecorderPath()).ga4MeasurementId(cfg.getGa4MeasurementId())
                .recorderEnabled(cfg.isRecorderEnabled())
                .umamiApiKeyCipher(cfg.getUmamiApiKeyCipher()).umamiApiKeyLast4(cfg.getUmamiApiKeyLast4())
                .createdAt(cfg.getCreatedAt()).updatedAt(cfg.getUpdatedAt())
                .build();
    }

    public UserAnalyticsConfig toUserAnalyticsConfigDomain(UserAnalyticsConfigBackupDto dto, User user) {
        if (dto == null) {
            return null;
        }
        UserAnalyticsConfig cfg = new UserAnalyticsConfig();
        cfg.setUuid(dto.getUuid());
        cfg.setUser(user);
        if (dto.getMode() != null) {
            cfg.setMode(dto.getMode());
        }
        if (dto.getProvider() != null) {
            cfg.setProvider(dto.getProvider());
        }
        cfg.setTrackingEnabled(dto.isTrackingEnabled());
        cfg.setReportingEnabled(dto.isReportingEnabled());
        cfg.setUmamiBaseUrl(dto.getUmamiBaseUrl());
        cfg.setUmamiWebsiteName(dto.getUmamiWebsiteName());
        cfg.setUmamiWebsiteId(dto.getUmamiWebsiteId());
        if (dto.getUmamiScriptPath() != null) {
            cfg.setUmamiScriptPath(dto.getUmamiScriptPath());
        }
        if (dto.getUmamiRecorderPath() != null) {
            cfg.setUmamiRecorderPath(dto.getUmamiRecorderPath());
        }
        cfg.setGa4MeasurementId(dto.getGa4MeasurementId());
        cfg.setRecorderEnabled(dto.isRecorderEnabled());
        cfg.setUmamiApiKeyCipher(dto.getUmamiApiKeyCipher());
        cfg.setUmamiApiKeyLast4(dto.getUmamiApiKeyLast4());
        cfg.setCreatedAt(dto.getCreatedAt());
        cfg.setUpdatedAt(dto.getUpdatedAt());
        return cfg;
    }

    // ---- System globals (announcements, visitor stats) ----

    public AnnouncementBackupDto toAnnouncementBackupDto(Announcement announcement) {
        if (announcement == null) {
            return null;
        }
        return AnnouncementBackupDto.builder()
                .uuid(announcement.getUuid()).title(announcement.getTitle()).message(announcement.getMessage())
                .targetRole(announcement.getTargetRole()).createdAt(announcement.getCreatedAt())
                .senderUuid(announcement.getSender() == null ? null : announcement.getSender().getUuid())
                .senderEmail(announcement.getSender() == null ? null : announcement.getSender().getEmail())
                .build();
    }

    public List<AnnouncementBackupDto> toAnnouncementBackupDtoList(List<Announcement> announcements) {
        if (announcements == null) {
            return Collections.emptyList();
        }
        return announcements.stream().filter(Objects::nonNull).map(this::toAnnouncementBackupDto).collect(Collectors.toList());
    }

    /** Sender is re-attached by the restore service (users must exist first). */
    public Announcement toAnnouncementDomain(AnnouncementBackupDto dto) {
        if (dto == null) {
            return null;
        }
        Announcement announcement = new Announcement();
        announcement.setUuid(dto.getUuid());
        announcement.setTitle(dto.getTitle());
        announcement.setMessage(dto.getMessage());
        announcement.setTargetRole(dto.getTargetRole());
        announcement.setCreatedAt(dto.getCreatedAt());
        // Sender rides as a uuid/email stub; the restore service re-attaches
        // it to the managed user it recreates (users come first in a restore).
        if (dto.getSenderUuid() != null || dto.getSenderEmail() != null) {
            User senderStub = new User();
            senderStub.setUuid(dto.getSenderUuid());
            senderStub.setEmail(dto.getSenderEmail());
            announcement.setSender(senderStub);
        }
        return announcement;
    }

    public List<Announcement> toAnnouncementDomainList(List<AnnouncementBackupDto> dtos) {
        if (dtos == null) {
            return null;
        }
        return dtos.stream().filter(Objects::nonNull).map(this::toAnnouncementDomain).collect(Collectors.toList());
    }

    public VisitorStatsBackupDto toVisitorStatsBackupDto(VisitorStats stats) {
        if (stats == null) {
            return null;
        }
        return VisitorStatsBackupDto.builder()
                .type(stats.getType()).refId(stats.getRefId()).count(stats.getCount())
                .updatedAt(stats.getUpdatedAt())
                .build();
    }

    public List<VisitorStatsBackupDto> toVisitorStatsBackupDtoList(List<VisitorStats> all) {
        if (all == null) {
            return Collections.emptyList();
        }
        return all.stream().filter(Objects::nonNull).map(this::toVisitorStatsBackupDto).collect(Collectors.toList());
    }

    public VisitorStats toVisitorStatsDomain(VisitorStatsBackupDto dto) {
        if (dto == null) {
            return null;
        }
        VisitorStats stats = new VisitorStats();
        stats.setType(dto.getType());
        stats.setRefId(dto.getRefId());
        stats.setCount(dto.getCount());
        stats.setUpdatedAt(dto.getUpdatedAt());
        return stats;
    }

    public List<VisitorStats> toVisitorStatsDomainList(List<VisitorStatsBackupDto> dtos) {
        if (dtos == null) {
            return null;
        }
        return dtos.stream().filter(Objects::nonNull).map(this::toVisitorStatsDomain).collect(Collectors.toList());
    }
}
