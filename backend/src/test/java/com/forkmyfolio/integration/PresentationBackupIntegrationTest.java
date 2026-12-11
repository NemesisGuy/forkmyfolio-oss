package com.forkmyfolio.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.forkmyfolio.dto.response.PortfolioBackupDto;
import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;
import com.forkmyfolio.model.ItemVisibilityUpdateCommand;
import com.forkmyfolio.model.SectionUpdateCommand;
import com.forkmyfolio.mapper.BackupMapper;
import com.forkmyfolio.model.Experience;
import com.forkmyfolio.model.PortfolioBackup;
import com.forkmyfolio.model.User;
import com.forkmyfolio.repository.ExperienceRepository;
import com.forkmyfolio.service.BackupService;
import com.forkmyfolio.service.PresentationConfigService;
import com.forkmyfolio.service.RestoreService;
import com.forkmyfolio.service.pdf.PresentationContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Phase 1 (D8): presentation config survives backup/restore; legacy backups restore cleanly. */
public class PresentationBackupIntegrationTest extends AbstractMySqlIntegrationTest {

    @Autowired private ExperienceRepository experienceRepository;
    @Autowired private BackupService backupService;
    @Autowired private BackupMapper backupMapper;
    @Autowired private RestoreService restoreService;
    @Autowired private PresentationConfigService presentationConfigService;

    private User owner;
    private String experienceUuid;

    @BeforeEach
    void seedOwner() {
        String suffix = runSuffix();
        owner = seedUser("presentation-backup-" + suffix + "@example.com",
                "presentation-backup-" + suffix, true);
        Experience experience = new Experience();
        experience.setUser(owner);
        experience.setJobTitle("Backup Role " + suffix);
        experience.setCompanyName("Backup Corp");
        experience.setStartDate(LocalDate.of(2020, 1, 1));
        experience.setDisplayOrder(0);
        experience.setVisible(true);
        experienceUuid = experienceRepository.save(experience).getUuid().toString();
    }

    @Test
    void presentationBlockRoundTrips() {
        configure(false, "EXCLUDE");
        PresentationContext before = presentationConfigService.resolve(owner,
                com.forkmyfolio.model.enums.PresentationFormat.FULL);

        // Build the backup from the DB-loaded user (UUID overload): the seeded
        // `owner` instance is detached with stale empty collections, which
        // produced an experience-less backup that only "passed" because the
        // old restore also failed to delete the live row (audit 2026-12-11).
        PortfolioBackup backup = backupService.createBackupForUser(owner.getUuid());
        assertThat(backup.getPresentation()).isNotNull();
        assertThat(backup.getExperiences()).isNotEmpty();
        assertThat(backup.getPresentation().getSections()).isNotEmpty();
        assertThat(backup.getPresentation().getItems()).isNotEmpty();
        PortfolioBackupDto dto = backupMapper.toDto(backup);
        assertThat(dto.getPresentation()).isNotNull();
        assertThat(dto.getPresentation().getSections()).isNotEmpty();
        assertThat(dto.getPresentation().getItems()).isNotEmpty();

        // Destroy the live config, then restore from the downloaded DTO.
        configure(true, "INCLUDE");
        PresentationContext changed = presentationConfigService.resolve(owner,
                com.forkmyfolio.model.enums.PresentationFormat.FULL);
        assertThat(changed.isSectionIncluded("contact")).isTrue();

        restoreService.restoreUserFromBackup(owner, backupMapper.toDomain(dto, owner));

        PresentationContext after = presentationConfigService.resolve(owner,
                com.forkmyfolio.model.enums.PresentationFormat.FULL);
        assertThat(after.isSectionIncluded("contact")).isEqualTo(before.isSectionIncluded("contact"));
        assertThat(after.visibility("EXPERIENCE", java.util.UUID.fromString(experienceUuid)))
                .isEqualTo(before.visibility("EXPERIENCE", java.util.UUID.fromString(experienceUuid)));
    }

    @Test
    void legacyBackupWithoutPresentationBlockRestoresCleanly() {
        configure(false, "EXCLUDE");
        PortfolioBackup backup = backupService.createBackupForUser(owner.getUuid());
        PortfolioBackupDto legacy = backupMapper.toDto(backup);
        legacy.setPresentation(null); // pre-Phase-1 file

        configure(true, "INCLUDE");
        restoreService.restoreUserFromBackup(owner, backupMapper.toDomain(legacy, owner));

        PresentationContext after = presentationConfigService.resolve(owner,
                com.forkmyfolio.model.enums.PresentationFormat.FULL);
        // The legacy backup never captured presentation config: leave current
        // values untouched instead of resetting or wiping them.
        assertThat(after.isSectionIncluded("contact")).isTrue();
        assertThat(after.visibility("EXPERIENCE", java.util.UUID.fromString(experienceUuid)))
                .isEqualTo(com.forkmyfolio.model.enums.ItemVisibility.INCLUDE);
    }

    private void configure(boolean contactIncluded, String fullVisibility) {
        presentationConfigService.updateSections(owner, List.of(
                new SectionUpdateCommand(PresentationFormat.FULL, "contact", contactIncluded, 7)));
        presentationConfigService.updateItems(owner, List.of(
                new ItemVisibilityUpdateCommand("EXPERIENCE", experienceUuid,
                        ItemVisibility.INHERIT, ItemVisibility.INHERIT, ItemVisibility.valueOf(fullVisibility))));
    }
}
