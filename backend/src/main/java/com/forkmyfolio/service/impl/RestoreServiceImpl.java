package com.forkmyfolio.service.impl;

import com.forkmyfolio.model.*;
import com.forkmyfolio.repository.*;
import com.forkmyfolio.service.RestoreService;
import com.forkmyfolio.service.UserService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import java.util.TreeMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Optional;
import java.util.Collections;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RestoreServiceImpl implements RestoreService {

    // Services
    private final UserService userService;
    private final EntityManager entityManager;

    // Repositories for data manipulation
    private final UserRepository userRepository;
    private final UserSkillRepository userSkillRepository;
    private final ProjectRepository projectRepository;
    private final ExperienceRepository experienceRepository;
    private final QualificationRepository qualificationRepository;
    private final TestimonialRepository testimonialRepository;
    private final PortfolioProfileRepository portfolioProfileRepository;
    private final AdditionalProjectRepository additionalProjectRepository;
    private final SkillRepository skillRepository;
    private final com.forkmyfolio.repository.ContactMessageRepository contactMessageRepository;
    // Audit hill climb (§27): extended backup domains
    private final com.forkmyfolio.repository.JobApplicationRepository jobApplicationRepository;
    private final com.forkmyfolio.repository.JobApplicationNoteRepository jobApplicationNoteRepository;
    private final com.forkmyfolio.repository.GuestPassRepository guestPassRepository;
    private final com.forkmyfolio.repository.UserAnalyticsConfigRepository userAnalyticsConfigRepository;
    private final com.forkmyfolio.repository.AnnouncementRepository announcementRepository;
    private final com.forkmyfolio.repository.VisitorStatsRepository visitorStatsRepository;
    private final com.forkmyfolio.service.PresentationConfigService presentationConfigService;
    private final CacheManager cacheManager;

    @Override
    @Transactional
    public void restoreFromBackup(com.forkmyfolio.model.PortfolioBackup backupData) {
        User currentUser = userService.getCurrentAuthenticatedUser();
        log.info("Initiating restore for user: {}", currentUser.getEmail());
        performRestore(currentUser, backupData);
    }

    @Override
    @Transactional
    public void restoreUserFromBackup(User targetUser, com.forkmyfolio.model.PortfolioBackup backupData) {
        log.info("Admin initiating restore for user: {}", targetUser.getEmail());
        // The caller loaded targetUser in its own (now closed) session, so it
        // arrives detached and performRestore's lazy collections throw
        // LazyInitializationException (found by DEV UAT 2026-12-11 — admin
        // single-user restore 500'd on every real call; mocked tests masked
        // it). Reload the managed instance inside this transaction.
        User managedUser = userRepository.findById(targetUser.getId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "User not found for restore: " + targetUser.getId()));
        performRestore(managedUser, backupData);
    }

    @Override
    @Transactional
    public void restoreSystemFromBackup(List<com.forkmyfolio.model.UserFullBackup> systemBackupData,
                                        List<com.forkmyfolio.model.Skill> catalogSkills) {
        // Legacy entry point: no announcement/visitor-stat blocks carried.
        restoreSystemFromBackup(systemBackupData, catalogSkills, null, null);
    }

    @Override
    @Transactional
    public void restoreSystemFromBackup(List<com.forkmyfolio.model.UserFullBackup> systemBackupData,
                                        List<com.forkmyfolio.model.Skill> catalogSkills,
                                        List<com.forkmyfolio.model.Announcement> announcements,
                                        List<com.forkmyfolio.model.VisitorStats> visitorStats) {
        log.warn("Initiating SYSTEM-WIDE restore. This is a destructive operation.");
        wipeAllData(); // Start from a clean slate

        // KNOWN_ISSUES §10: rebuild the global catalogue FIRST, so the
        // per-user restore below attaches user skills to catalogue rows
        // (preserving uuids and admin state) instead of re-creating partial
        // stand-ins for whatever happens to be referenced.
        restoreSkillCatalog(catalogSkills);

        for (com.forkmyfolio.model.UserFullBackup userBackup : systemBackupData) {
            if (userBackup == null || userBackup.getUser() == null) {
                continue;
            }
            User userFromBackup = userBackup.getUser();
            com.forkmyfolio.model.PortfolioBackup portfolioFromBackup = userBackup.getPortfolio();

            log.info("Restoring user: {}", userFromBackup.getEmail());
            // Find existing user or create a new one from the backup.
            User existingUser = userRepository.findByEmail(userFromBackup.getEmail()).orElse(null);
            User restoredUser;
            if (existingUser == null) {
                log.info("User {} not found. Creating new user from backup.", userFromBackup.getEmail());
                if (userFromBackup.getPassword() == null || userFromBackup.getPassword().isBlank()) {
                    log.warn("Backup for {} contains no password hash (legacy/V2 backup). "
                            + "Account will be created without a usable password; use password recovery to set one.",
                            userFromBackup.getEmail());
                }
                restoredUser = userRepository.save(userFromBackup);
            } else {
                // Update non-sensitive profile fields. Restore password hash only if the
                // backup carries one (V3+); otherwise preserve the existing hash.
                existingUser.setFirstName(userFromBackup.getFirstName());
                existingUser.setLastName(userFromBackup.getLastName());
                existingUser.setSlug(userFromBackup.getSlug());
                existingUser.setProfileImageUrl(userFromBackup.getProfileImageUrl());
                existingUser.setRoles(userFromBackup.getRoles());
                existingUser.setActive(userFromBackup.isActive());
                existingUser.setProvider(userFromBackup.getProvider());
                existingUser.setTermsAcceptedAt(userFromBackup.getTermsAcceptedAt());
                existingUser.setTermsVersion(userFromBackup.getTermsVersion());
                if (userFromBackup.getPassword() != null && !userFromBackup.getPassword().isBlank()) {
                    existingUser.setPassword(userFromBackup.getPassword());
                }
                // Backup fidelity: restore the password-change timestamp only
                // when the backup carries one (V3+). Legacy backups have neither
                // the hash nor the timestamp — preserving the existing value
                // avoids forcing a password change on users who don't need one.
                if (userFromBackup.getPasswordLastChangedAt() != null) {
                    existingUser.setPasswordLastChangedAt(userFromBackup.getPasswordLastChangedAt());
                }
                restoredUser = userRepository.save(existingUser);
            }

            // Restore the portfolio data for this user
            performRestore(restoredUser, portfolioFromBackup);
        }

        // Audit hill climb (§27): platform-global domains. Legacy files carry
        // neither block (null) — tables stay wiped/empty exactly as before.
        // Read receipts deliberately not restored (announcements reappear unread).
        if (announcements != null) {
            announcements.stream().filter(Objects::nonNull).forEach(announcement -> {
                announcement.setId(null);
                announcement.setSender(resolveAnnouncementSender(announcement.getSender()));
            });
            announcementRepository.saveAll(announcements.stream().filter(Objects::nonNull).collect(Collectors.toList()));
            log.info("Restored {} announcement(s) from system backup.", announcements.size());
        }
        if (visitorStats != null) {
            visitorStats.stream().filter(Objects::nonNull).forEach(stats -> stats.setId(null));
            visitorStatsRepository.saveAll(visitorStats.stream().filter(Objects::nonNull).collect(Collectors.toList()));
            log.info("Restored {} visitor-stat counter(s) from system backup.", visitorStats.size());
        }
        log.info("System-wide restore completed.");
    }

    /**
     * Re-attaches an announcement sender (carried as a uuid/email stub by the
     * backup mapper) to the managed user recreated during system restore.
     * Unknown senders degrade to a null sender rather than failing the restore.
     */
    private User resolveAnnouncementSender(User stub) {
        if (stub == null) {
            return null;
        }
        if (stub.getUuid() != null) {
            Optional<User> byUuid = userRepository.findByUuid(stub.getUuid());
            if (byUuid.isPresent()) {
                return byUuid.get();
            }
        }
        if (stub.getEmail() != null) {
            return userRepository.findByEmail(stub.getEmail()).orElse(null);
        }
        return null;
    }

    /**
     * Re-inserts the global skills catalogue carried by a system backup
     * (KNOWN_ISSUES &#167;10).
     *
     * <p>Previously the wipe deleted every catalogue row and only the skills
     * that user data referenced were recreated (by name, with fresh uuids and
     * default metadata): unreferenced catalogue rows, the catalogue-owned
     * metadata (category, icon, description, default level) and the admin
     * {@code visible} override were all lost — none of which a seed file can
     * reconstruct after the fact.
     *
     * <p>Legacy backup files carry no catalogue ({@code null}/empty): log and
     * skip, keeping the old on-demand behaviour for those files.
     *
     * <p>Matching is by uuid first (identity preserved across restore), then
     * by case-insensitive name. An existing row keeps its identity (uuid,
     * name) and receives the backup's catalogue-owned fields — for a system
     * restore the backup is authoritative.
     */
    private void restoreSkillCatalog(List<com.forkmyfolio.model.Skill> catalogSkills) {
        if (catalogSkills == null || catalogSkills.isEmpty()) {
            log.info("Backup carries no skills catalogue (legacy format); "
                    + "referenced skills will be recreated on demand during user restore.");
            return;
        }

        // Normally empty straight after wipeAllData(); kept as a real upsert
        // so the method stays safe against live data as well.
        Map<UUID, Skill> byUuid = new HashMap<>();
        Map<String, Skill> byLowerName = new HashMap<>();
        for (Skill existing : skillRepository.findAll()) {
            if (existing == null) {
                continue;
            }
            if (existing.getUuid() != null) {
                byUuid.put(existing.getUuid(), existing);
            }
            if (StringUtils.hasText(existing.getName())) {
                byLowerName.put(existing.getName().toLowerCase(), existing);
            }
        }

        int inserted = 0;
        int updated = 0;
        for (Skill incoming : catalogSkills) {
            if (incoming == null || !StringUtils.hasText(incoming.getName())) {
                continue;
            }
            Skill target = incoming.getUuid() != null ? byUuid.get(incoming.getUuid()) : null;
            if (target == null) {
                target = byLowerName.get(incoming.getName().toLowerCase());
            }
            if (target == null) {
                if (incoming.getUuid() == null) {
                    incoming.setUuid(UUID.randomUUID());
                }
                skillRepository.save(incoming);
                inserted++;
            } else {
                target.setCategory(incoming.getCategory());
                target.setDescription(incoming.getDescription());
                target.setIcon(incoming.getIcon());
                target.setLevel(incoming.getLevel());
                target.setVisible(incoming.isVisible());
                skillRepository.save(target);
                updated++;
            }
        }
        // Make the catalogue visible to the per-user restore's skill caches
        // that run next (same transaction, explicit flush = deterministic).
        entityManager.flush();
        log.info("Skills catalogue restored: {} inserted, {} updated ({} entries in backup).",
                inserted, updated, catalogSkills.size());
    }

    @Override
    @Transactional
    public void wipeAllData() {
        log.warn("Wiping all portfolio and user data from the database.");
        // Disable FK checks to avoid constraint violations during bulk delete
        entityManager.createNativeQuery("SET FOREIGN_KEY_CHECKS=0").executeUpdate();
        try {
            // Delete child tables first
            entityManager.createNativeQuery("DELETE FROM contact_messages").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM refresh_tokens").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM announcement_reads").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM user_skills").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM project_skills").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM experience_skills").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM projects").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM key_features").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM experiences").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM qualifications").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM testimonials").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM additional_projects").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM portfolio_profiles").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM announcements").executeUpdate();
            // Phase 10 (Workstream 4): these user-scoped tables were previously
            // missed, leaving orphaned rows pointing at deleted users after a
            // system restore (FK checks are disabled during the wipe).
            entityManager.createNativeQuery("DELETE FROM user_settings").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM guest_passes").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM job_application_notes").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM job_applications").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM user_analytics_config").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM visitor_stats").executeUpdate();
            // Phase 1: presentation config is user-scoped and must not survive
            // a system wipe as an orphan.
            entityManager.createNativeQuery("DELETE FROM presentation_item_visibility").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM presentation_section_config").executeUpdate();
            // Users and Skills are top-level
            entityManager.createNativeQuery("DELETE FROM users").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM skills").executeUpdate();
        } finally {
            entityManager.createNativeQuery("SET FOREIGN_KEY_CHECKS=1").executeUpdate();
        }
        log.info("All data wiped successfully.");
    }

    /**
     * The core, reusable logic for restoring a single user's portfolio data.
     *
     * @param user       The user entity to restore data for.
     * @param backupData The domain container containing the portfolio data.
     */
    private void performRestore(User user, com.forkmyfolio.model.PortfolioBackup backupData) {
        if (backupData == null) {
            backupData = new com.forkmyfolio.model.PortfolioBackup();
        }
        // 1. Clear existing portfolio data for the user to ensure a clean restore
        if (user.getUserSkills() != null && !user.getUserSkills().isEmpty()) {
            userSkillRepository.deleteAll(user.getUserSkills());
            user.getUserSkills().clear();
        }
        if (user.getProjects() != null && !user.getProjects().isEmpty()) {
            projectRepository.deleteAll(user.getProjects());
            user.getProjects().clear();
        }
        if (user.getExperiences() != null && !user.getExperiences().isEmpty()) {
            experienceRepository.deleteAll(user.getExperiences());
            user.getExperiences().clear();
        }
        if (user.getQualifications() != null) {
            qualificationRepository.deleteAll(user.getQualifications());
            user.getQualifications().clear();
        }
        if (user.getTestimonials() != null) {
            testimonialRepository.deleteAll(user.getTestimonials());
            user.getTestimonials().clear();
        }

        if (user.getPortfolioProfile() != null) {
            PortfolioProfile profileToDelete = user.getPortfolioProfile();
            user.setPortfolioProfile(null);
            portfolioProfileRepository.delete(profileToDelete);
        }

        entityManager.flush();

        // 2. Restore Portfolio Profile
        if (backupData.getProfile() != null) {
            PortfolioProfile profile = backupData.getProfile();
            profile.setUser(user); // Ensure the association is correctly set to the managed user
            user.setPortfolioProfile(profile);
            portfolioProfileRepository.save(profile);
        }

        // 3. Restore Skills
        // FIX: Use a case-insensitive TreeMap for the skill cache.
        Map<String, Skill> skillCache = skillRepository.findAll().stream()
                .filter(s -> s != null && StringUtils.hasText(s.getName()))
                .collect(Collectors.toMap(
                        Skill::getName,
                        Function.identity(),
                        (existing, replacement) -> existing,
                        () -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER)));

        List<UserSkill> restoredUserSkills = Optional.ofNullable(backupData.getSkills())
                .orElse(Collections.emptyList())
                .stream()
                .filter(Objects::nonNull)
                .filter(us -> us.getSkill() != null && StringUtils.hasText(us.getSkill().getName()))
                .map(userSkill -> {
                    Skill originalSkill = userSkill.getSkill();
                    String skillName = originalSkill.getName();
                    Skill skill = skillCache.computeIfAbsent(skillName, name -> {
                        Skill newSkill = new Skill();
                        newSkill.setName(name);
                        newSkill.setCategory(originalSkill.getCategory());
                        newSkill.setIcon(originalSkill.getIcon());
                        return skillRepository.save(newSkill);
                    });
                    userSkill.setUser(user);
                    userSkill.setSkill(skill);
                    // Phase 10 (Workstream 4) FIX: preserve the backed-up
                    // visibility. This previously forced setVisible(true),
                    // silently un-hiding skills the user had hidden before
                    // the backup was taken (the mapper already copied the
                    // DTO's visible flag onto the entity).

                    if (!StringUtils.hasText(userSkill.getDescription())) {
                        userSkill.setDescription(skill.getDescription());
                    }
                    return userSkill;
                }).collect(Collectors.toList());
        userSkillRepository.saveAll(restoredUserSkills);

        // Create a lookup map for the newly saved skills
        Map<String, Skill> restoredSkillMap = restoredUserSkills.stream()
                .map(UserSkill::getSkill)
                .filter(Objects::nonNull)
                .filter(s -> StringUtils.hasText(s.getName()))
                .distinct()
                .collect(Collectors.toMap(Skill::getName, Function.identity(), (a, b) -> a));

        // 4. Restore Projects, Experiences, etc., using the restored skills
        if (backupData.getProjects() != null) {
            List<Project> projects = backupData.getProjects().stream().map(project -> {
                project.setUser(user);
                Set<Skill> skills = Optional.ofNullable(project.getSkills())
                        .orElse(Collections.emptySet())
                        .stream()
                        .filter(Objects::nonNull)
                        .map(s -> restoredSkillMap.get(s.getName()))
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
                project.setSkills(skills);
                return project;
            }).collect(Collectors.toList());
            projectRepository.saveAll(projects);
        }

        if (backupData.getExperiences() != null) {
            List<Experience> experiences = backupData.getExperiences().stream().map(experience -> {
                experience.setUser(user);
                Set<Skill> skills = Optional.ofNullable(experience.getSkills())
                        .orElse(Collections.emptySet())
                        .stream()
                        .filter(Objects::nonNull)
                        .map(s -> restoredSkillMap.get(s.getName()))
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
                experience.setSkills(skills);
                return experience;
            }).collect(Collectors.toList());
            experienceRepository.saveAll(experiences);
        }

        if (backupData.getQualifications() != null) {
            List<Qualification> qualifications = backupData.getQualifications().stream()
                    .peek(q -> q.setUser(user))
                    .collect(Collectors.toList());
            qualificationRepository.saveAll(qualifications);
        }

        if (backupData.getTestimonials() != null) {
            List<Testimonial> testimonials = backupData.getTestimonials().stream()
                    .peek(t -> t.setUser(user))
                    .collect(Collectors.toList());
            testimonialRepository.saveAll(testimonials);
        }

        // K2 (§26b): additional projects are replaced ONLY when the backup
        // carries the block (non-null, cf. the presentation block below).
        // Legacy backups leave the user's current rows untouched — unlike
        // the sections above, they are NOT cleared in step 1.
        if (backupData.getAdditionalProjects() != null && additionalProjectRepository != null) {
            if (user.getAdditionalProjects() != null && !user.getAdditionalProjects().isEmpty()) {
                additionalProjectRepository.deleteAll(user.getAdditionalProjects());
                user.getAdditionalProjects().clear();
            }
            // Flush the deletes before re-inserting the same UUIDs (unique
            // constraint would otherwise see insert-before-delete ordering).
            entityManager.flush();
            List<AdditionalProject> additionalProjects = backupData.getAdditionalProjects().stream()
                    .filter(Objects::nonNull)
                    .peek(ap -> ap.setUser(user))
                    .collect(Collectors.toList());
            additionalProjectRepository.saveAll(additionalProjects);
            if (user.getAdditionalProjects() != null) {
                user.getAdditionalProjects().addAll(additionalProjects);
            }
            log.info("Restored {} additional project(s) for user {}", additionalProjects.size(), user.getEmail());
        }

        // 5. Phase 10 (Workstream 4): restore per-user setting overrides.
        // Upsert semantics — update matching overrides in place, add new ones
        // through the cascade collection, and orphan-remove ones the backup
        // no longer contains. A delete-then-reinsert was tried first and
        // rejected: Hibernate flushes INSERTs before DELETEs, so re-inserting
        // a (user_id, name) pair that is being deleted in the same flush
        // violates the unique constraint. Legacy backups predate this field
        // (null): leave the user's current settings untouched rather than
        // wiping them — old backups must restore without destroying data
        // they never captured.
        if (backupData.getSettings() != null) {
            if (user.getUserSettings() == null) {
                user.setUserSettings(new HashSet<>());
            }
            Map<String, UserSetting> existingByName = user.getUserSettings().stream()
                    .filter(s -> s != null && StringUtils.hasText(s.getName()))
                    .collect(Collectors.toMap(UserSetting::getName, Function.identity(), (a, b) -> a));
            Set<String> backupNames = new HashSet<>();
            for (UserSetting incoming : backupData.getSettings()) {
                if (incoming == null || !StringUtils.hasText(incoming.getName())) {
                    continue;
                }
                backupNames.add(incoming.getName());
                UserSetting current = existingByName.get(incoming.getName());
                if (current != null) {
                    current.setValue(incoming.getValue());
                } else {
                    incoming.setUser(user);
                    user.getUserSettings().add(incoming);
                }
            }
            // Overrides the backup does not carry are removed (orphanRemoval).
            user.getUserSettings().removeIf(s -> s != null && s.getName() != null
                    && !backupNames.contains(s.getName()));
            log.info("Synced {} user setting overrides from backup for user {}", backupNames.size(), user.getEmail());
        }

        // Phase 1 (D8): an additive presentation block is upserted; legacy
        // backups (null block) restore cleanly and leave current config alone.
        if (backupData.getPresentation() != null && presentationConfigService != null) {
            presentationConfigService.restorePresentation(user, backupData.getPresentation());
        }

        // Audit hill climb (§27): extended per-user domains. Additive
        // semantics like presentation/additionalProjects — a null block
        // (legacy backup) leaves the user's current rows untouched; a present
        // block fully replaces them (flush deletes before re-inserting UUIDs).
        if (backupData.getJobApplications() != null) {
            List<JobApplication> existingApps = jobApplicationRepository.findByOwner(user);
            existingApps.forEach(app -> {
                if (app.getNotes() != null && !app.getNotes().isEmpty()) {
                    jobApplicationNoteRepository.deleteAll(app.getNotes());
                }
            });
            jobApplicationRepository.deleteAll(existingApps);
            entityManager.flush();
            List<JobApplication> incomingApps = backupData.getJobApplications().stream()
                    .filter(Objects::nonNull)
                    .peek(app -> {
                        app.setId(null);
                        app.setOwner(user);
                        if (app.getNotes() != null) {
                            app.getNotes().forEach(note -> {
                                note.setId(null);
                                note.setJobApplication(app);
                            });
                        }
                    })
                    .collect(Collectors.toList());
            jobApplicationRepository.saveAll(incomingApps);
            log.info("Restored {} job application(s) for user {}", incomingApps.size(), user.getEmail());
        }

        if (backupData.getContactMessages() != null) {
            contactMessageRepository.deleteByUser(user);
            entityManager.flush();
            List<ContactMessage> incomingMessages = backupData.getContactMessages().stream()
                    .filter(Objects::nonNull)
                    .peek(msg -> {
                        msg.setId(null);
                        msg.setUser(user);
                    })
                    .collect(Collectors.toList());
            contactMessageRepository.saveAll(incomingMessages);
            log.info("Restored {} contact message(s) for user {}", incomingMessages.size(), user.getEmail());
        }

        if (backupData.getGuestPasses() != null) {
            guestPassRepository.deleteByOwner(user);
            entityManager.flush();
            List<GuestPass> incomingPasses = backupData.getGuestPasses().stream()
                    .filter(Objects::nonNull)
                    .peek(pass -> {
                        pass.setId(null);
                        pass.setOwner(user);
                    })
                    .collect(Collectors.toList());
            guestPassRepository.saveAll(incomingPasses);
            log.info("Restored {} guest pass(es) for user {}", incomingPasses.size(), user.getEmail());
        }

        if (backupData.getUserAnalyticsConfig() != null) {
            userAnalyticsConfigRepository.deleteByUserId(user.getId());
            entityManager.flush();
            UserAnalyticsConfig incomingConfig = backupData.getUserAnalyticsConfig();
            incomingConfig.setId(null);
            incomingConfig.setUser(user);
            userAnalyticsConfigRepository.save(incomingConfig);
            log.info("Restored analytics configuration for user {}", user.getEmail());
        }

        // A restore replaces projects/skills/settings directly in the DB,
        // bypassing the mutation services that normally evict the DTO caches.
        evictOwnerDtoCaches();
    }

    /** Best-effort invalidation of the shared owner DTO caches after a restore. */
    private void evictOwnerDtoCaches() {
        if (cacheManager == null) {
            return;
        }
        for (String name : new String[] { "userProjectDtos", "userSkillDtos", "userSettingDtos",
                "publicPortfolios" }) {
            try {
                Cache cache = cacheManager.getCache(name);
                if (cache != null) {
                    cache.clear();
                }
            } catch (RuntimeException e) {
                log.warn("Could not clear cache '{}' after restore: {}", name, e.getMessage());
            }
        }
    }
}