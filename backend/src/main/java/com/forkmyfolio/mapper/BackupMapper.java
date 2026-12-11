package com.forkmyfolio.mapper;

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
}
