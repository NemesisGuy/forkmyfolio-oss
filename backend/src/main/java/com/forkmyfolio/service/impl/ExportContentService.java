package com.forkmyfolio.service.impl;

import com.forkmyfolio.model.AdditionalProject;
import com.forkmyfolio.model.Experience;
import com.forkmyfolio.model.PortfolioProfile;
import com.forkmyfolio.model.Project;
import com.forkmyfolio.model.Qualification;
import com.forkmyfolio.model.Skill;
import com.forkmyfolio.model.Testimonial;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.UserSetting;
import com.forkmyfolio.util.ExperienceOrdering;
import com.forkmyfolio.model.enums.CoverLetterExportMode;
import com.forkmyfolio.model.enums.ExportMode;
import com.forkmyfolio.model.enums.ExportVisibility;
import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;
import com.forkmyfolio.repository.AdditionalProjectRepository;
import com.forkmyfolio.repository.ExperienceRepository;
import com.forkmyfolio.repository.PortfolioProfileRepository;
import com.forkmyfolio.repository.ProjectRepository;
import com.forkmyfolio.repository.QualificationRepository;
import com.forkmyfolio.repository.UserSettingRepository;
import com.forkmyfolio.service.pdf.ExportPreferences;
import com.forkmyfolio.service.pdf.ItemVisibilityResolver;
import com.forkmyfolio.service.pdf.PortfolioData;
import com.forkmyfolio.service.pdf.PresentationContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Single source of truth for WHAT content goes into an export (PDF or
 * Markdown). Both generation services delegate every content-selection
 * decision here so their visibility behaviour can never drift — Phase 8,
 * PRV-1 (security defect).
 *
 * <p>
 * PRV-1 root cause: the export services previously pulled items straight
 * from the repositories WITHOUT the visibility filters the public portfolio
 * pages apply (see {@code PortfolioMapper}: per-section
 * {@code filter(X::isVisible)}). A guest could therefore download hidden
 * experiences/projects/qualifications from a public portfolio, and the
 * contact line leaked the ACCOUNT email instead of the public contact
 * email. This service re-implements the public pages' rule set exactly and
 * adds the owner-view escape hatch approved for Phase 8:
 *
 * <ul>
 *   <li>{@link ExportVisibility#PUBLIC} — guest downloads and
 *       authenticated users downloading someone else's portfolio. Only
 *       publicly visible items; summary honours the profile's own section
 *       toggle; contact email is the profile's {@code publicEmail} (never
 *       the account login email). The owner's personal {@code export.*}
 *       preferences are IGNORED here — public exports must behave exactly
 *       like the public portfolio pages no matter how the owner configures
 *       their own downloads. The ONE exception is the separate
 *       {@code export.coverletter.public} switch (Phase 0.26), an explicit
 *       opt-in to include the cover letter in visitors' downloads.</li>
 *   <li>{@link ExportVisibility#OWNER} — resolved in the controller by
 *       comparing the current authenticated principal with the portfolio
 *       owner; authentication NEVER grants another user's hidden content.
 *       Includes the owner's non-public content, shaped by the owner's
 *       Phase 8.3 export preferences (mode + section toggles).</li>
 * </ul>
 *
 * <p>
 * Phase 8.3 (export preferences): for OWNER exports the owner's
 * {@code export.*} UserSetting overrides are resolved into an
 * {@link ExportPreferences} value (safe fallbacks — missing, partial or
 * malformed settings can never fail an export) and applied as content
 * SELECTION: a disabled section simply yields an empty list, which every
 * renderer already skips, so PDF and Markdown selection can never drift.
 * The BRIEF mode flag is carried on {@link PortfolioData} and applied at
 * render time (long-form descriptions omitted, bullet lists capped).
 *
 * <p>
 * Adheres to NAG-01 (DBR): operates on entities and maps; the returned
 * {@link PortfolioData} carries derived, privacy-safe contact/summary/
 * image fields in addition to the raw section lists so renderers never
 * re-derive privacy decisions.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ExportContentService {

    private final PortfolioProfileRepository portfolioProfileRepository;
    private final AdditionalProjectRepository additionalProjectRepository;
    private final ExperienceRepository experienceRepository;
    private final ProjectRepository projectRepository;
    private final QualificationRepository qualificationRepository;
    private final UserSettingRepository userSettingRepository;

    /** §27o: public origin for absolute "see more" links in exports (empty = none). */
    @org.springframework.beans.factory.annotation.Value("${app.public-base-url:}")
    private String publicBaseUrl;

    /**
     * §27q: the owner's own download render mode from {@code export.mode}
     * (FULL when unset/malformed). Exposed for the download controller —
     * controllers must not touch repositories/entities (NAG-01).
     */
    @Transactional(readOnly = true)
    public ExportMode resolveOwnerExportMode(User owner) {
        try {
            String raw = userSettingRepository.findByUserAndName(owner, ExportPreferences.MODE_SETTING)
                    .map(UserSetting::getValue)
                    .orElse(null);
            return raw != null && "BRIEF".equalsIgnoreCase(raw.trim()) ? ExportMode.BRIEF : ExportMode.FULL;
        } catch (RuntimeException ignored) {
            return ExportMode.FULL;
        }
    }

    /**
     * Builds the export content for the given portfolio owner under the
     * given visibility contract. MUST be called inside a transaction (the
     * generation services already are): lazy collections (user skills,
     * testimonials) are initialized here.
     *
     * @param owner      the portfolio owner whose content is exported.
     * @param visibility PUBLIC (privacy-filtered, prefs ignored) or OWNER
     *                   (full own data, shaped by the owner's export prefs).
     * @return the assembled, privacy-respecting export data set.
     */
    @Transactional
    public PortfolioData buildExportData(User owner, ExportVisibility visibility) {
        PortfolioProfile profile = portfolioProfileRepository.findByUser(owner)
                .orElseThrow(() -> new IllegalStateException(
                        "Portfolio profile not found for user: " + owner.getEmail()));

        boolean publicView = visibility == ExportVisibility.PUBLIC;

        // Phase 8.3: the owner's export preferences apply ONLY to their own
        // (OWNER) exports. PUBLIC exports ignore them entirely — with one
        // deliberate exception: the separate PUBLIC cover-letter switch
        // (Phase 0.26), which the owner must opt into explicitly.
        Map<String, String> settingOverrides = loadExportSettingOverrides(owner);
        // §27q: PUBLIC exports default to FULL (byte-identical history),
        // except the owner's explicit public-version setting may select
        // the BRIEF render mode for visitors. Visibility filtering is
        // unchanged (publicView still gates hidden content everywhere).
        ExportPreferences prefs = publicView
                ? new ExportPreferences(
                        ExportPreferences.parsePublicMode(
                                settingOverrides.get(ExportPreferences.PUBLIC_MODE_SETTING)),
                        true, true, true, true, true, true, true, CoverLetterExportMode.OFF)
                : ExportPreferences.fromUserSettings(settingOverrides);
        CoverLetterExportMode coverLetterMode = publicView
                ? ExportPreferences.parsePublicCoverLetterMode(
                        settingOverrides.get(ExportPreferences.PUBLIC_COVER_LETTER_MODE_SETTING))
                : prefs.coverLetterMode();

        List<Experience> experiences = ExperienceOrdering.sort(selectSection(
                experienceRepository.findByUserOrderByDisplayOrderAsc(owner),
                prefs.experience(),
                publicView, "experience", Experience::isVisible));

        List<Project> projects = selectSection(
                projectRepository.findByUserOrderByDisplayOrderAsc(owner),
                prefs.projects(),
                publicView, "project", Project::isVisible);

        // §27p/§27q: BRIEF render mode gets the featured-shortlist default
        // (max 6 featured, display order) + see-more link. Applies to OWNER
        // exports (export.mode) and to PUBLIC exports when the owner set
        // export.mode.public=BRIEF. Hidden projects never count (visible-only).
        String seeMoreProjectsUrl = null;
        long seeMoreProjectsCount = 0;
        if (prefs.mode() == ExportMode.BRIEF && prefs.projects()) {
            java.util.Set<java.util.UUID> briefExcludedPublic = new java.util.HashSet<>();
            List<Project> briefProjects = new java.util.ArrayList<>();
            for (Project proj : projects) {
                // Website-visibility rule: the featured flag only matters for
                // projects visitors can see. Hidden featured projects stay
                // out of the visitor-facing shortlist (they remain in OWNER
                // exports via the selected list, just below the cap line —
                // here they are neither kept nor counted).
                if (proj.isVisible() && proj.isFeatured()) {
                    briefProjects.add(proj);
                } else if (proj.isVisible()) {
                    briefExcludedPublic.add(proj.getUuid());
                }
            }
            if (briefProjects.size() > 6) {
                for (Project dropped : briefProjects.subList(6, briefProjects.size())) {
                    if (dropped.isVisible()) {
                        briefExcludedPublic.add(dropped.getUuid());
                    }
                }
                briefProjects = new java.util.ArrayList<>(briefProjects.subList(0, 6));
            }
            projects = briefProjects;
            String seeMoreBase = publicBaseUrl == null ? "" : publicBaseUrl.trim().replaceAll("/+$", "");
            if (!briefExcludedPublic.isEmpty() && !seeMoreBase.isEmpty()) {
                seeMoreProjectsUrl = seeMoreBase + "/" + owner.getSlug() + "/projects";
                seeMoreProjectsCount = briefExcludedPublic.size();
            }
        }

        // K2 (§26b): additional projects are visible-only in every export
        // context (hidden entries never leak, even to the owner), ordered,
        // and gated on the projects section for OWNER exports. PUBLIC
        // exports use default prefs (projects enabled), so visible entries
        // are always included there.
        List<AdditionalProject> additionalProjects = prefs.projects()
                ? additionalProjectRepository.findByUserAndVisibleTrueOrderByDisplayOrderAsc(owner)
                : List.of();

        List<Qualification> qualifications = selectSection(
                qualificationRepository.findByUserOrderByCompletionYearDescStartYearDesc(owner),
                prefs.qualifications(),
                publicView, "qualification", Qualification::isVisible);

        List<Skill> skills = owner.getUserSkills().stream()
                .filter(userSkill -> !publicView || userSkill.isVisible())
                .map(userSkill -> {
                    Skill globalSkill = userSkill.getSkill();
                    // Transient Skill carrying user-specific proficiency data,
                    // exactly as the previous inline assembly did.
                    Skill exportSkill = new Skill();
                    exportSkill.setName(globalSkill.getName());
                    exportSkill.setCategory(globalSkill.getCategory());
                    exportSkill.setIcon(globalSkill.getIcon());
                    exportSkill.setLevel(userSkill.getLevel());
                    exportSkill.setDescription(userSkill.getDescription());
                    exportSkill.setVisible(userSkill.isVisible());
                    return exportSkill;
                })
                .collect(Collectors.toList());
        if (!prefs.skills()) {
            skills = List.of();
        }

        // Testimonials are selected with the same visibility contract;
        // Phase 8.3 adds their rendering (Markdown + current-generation PDF
        // templates) gated on the owner's testimonial section toggle.
        List<Testimonial> testimonials = (publicView
                ? owner.getTestimonials().stream().filter(Testimonial::isVisible)
                : owner.getTestimonials().stream())
                .filter(testimonial -> prefs.testimonials())
                .collect(Collectors.toList());

        // Profile summary: public view mirrors the public pages, which hide
        // the summary section when the profile's own visibility toggle is
        // off; owner view honours the owner's export summary toggle.
        boolean includeSummary = publicView ? profile.isVisible() : prefs.summary();

        // Contact email: the public pages NEVER expose the account login
        // email (only profile.publicEmail is rendered). Owner view falls
        // back to the account email to preserve the owner's current
        // Markdown-export behaviour for their own files. The owner's
        // contact toggle removes the whole contact block when disabled.
        String contactEmail;
        if (!prefs.contact()) {
            contactEmail = "";
        } else {
            contactEmail = profile.getPublicEmail() != null && !profile.getPublicEmail().isBlank()
                    ? profile.getPublicEmail()
                    : (publicView ? "" : owner.getEmail());
        }

        if (log.isDebugEnabled()) {
            log.debug("Export data assembled [user='{}', visibility={}, mode={}, experiences={}, projects={}, qualifications={}, skills={}, testimonials={}, summary={}, contact={}]",
                    owner.getSlug(), visibility, prefs.mode(), experiences.size(), projects.size(),
                    qualifications.size(), skills.size(), testimonials.size(),
                    includeSummary, prefs.contact());
        }

        return new PortfolioData(
                profile,
                experiences,
                qualifications,
                projects,
                skills,
                testimonials,
                contactEmail,
                includeSummary,
                prefs.contact(),
                prefs.mode(),
                owner.getProfileImageUrl(),
                // Phase 0.19 / 0.26: the letter text is always attached; the
                // resolved mode is the single gate. For OWNER exports the
                // owner's own choice applies. PUBLIC exports resolve to
                // IN_PDF only when the owner explicitly enabled the separate
                // public switch, otherwise OFF — visitors never receive the
                // letter by default (PRV-1).
                profile.getCoverLetterTemplate(),
                coverLetterMode,
                additionalProjects,
                seeMoreProjectsUrl, seeMoreProjectsCount);
    }

    /**
     * Phase 1: content selection with an owner-resolved presentation config.
     * The two-argument method remains the single source of truth for PUBLIC
     * exports and for every untouched caller; a PUBLIC request or a DEFAULT
     * context delegates straight to it, so existing bytes are unchanged.
     *
     * <p>
     * PRV-1: owner presentation config is NEVER consulted for PUBLIC exports.
     */
    @Transactional
    public PortfolioData buildExportData(User owner, ExportVisibility visibility, PresentationContext context) {
        if (visibility == ExportVisibility.PUBLIC || context == null || context.isDefault()) {
            return buildExportData(owner, visibility);
        }

        PortfolioProfile profile = portfolioProfileRepository.findByUser(owner)
                .orElseThrow(() -> new IllegalStateException(
                        "Portfolio profile not found for user: " + owner.getEmail()));

        ExportPreferences base = ExportPreferences.fromUserSettings(loadExportSettingOverrides(owner));
        ExportPreferences prefs = new ExportPreferences(
                context.mode() == null ? base.mode() : context.mode(),
                context.isSectionIncluded("summary"),
                context.isSectionIncluded("experience"),
                context.isSectionIncluded("projects"),
                context.isSectionIncluded("skills"),
                context.isSectionIncluded("qualifications"),
                context.isSectionIncluded("testimonials"),
                context.isSectionIncluded("contact"),
                base.coverLetterMode());

        List<Experience> experiences = ExperienceOrdering.sort(selectWithPresentation(
                experienceRepository.findByUserOrderByDisplayOrderAsc(owner),
                prefs.experience(), "experience", "EXPERIENCE",
                Experience::getUuid, Experience::isVisible, context));
        List<Project> projects = selectWithPresentation(
                projectRepository.findByUserOrderByDisplayOrderAsc(owner),
                prefs.projects(), "projects", "PROJECT",
                Project::getUuid, Project::isVisible, context);

        // §27o: BRIEF projects default to the featured shortlist (max 6, in
        // display order). The per-item Brief matrix still wins: explicit
        // INCLUDE keeps a non-featured project, explicit EXCLUDE drops a
        // featured one — the featured flag only supplies the INHERIT default.
        // Excluded-but-public projects feed the "See more projects (N)" link;
        // FULL and WEBSITE keep every selected project (no link).
        String seeMoreProjectsUrl = null;
        long seeMoreProjectsCount = 0;
        if (context.format() == PresentationFormat.BRIEF && prefs.projects()) {
            java.util.Set<java.util.UUID> briefExcludedPublic = new java.util.HashSet<>();
            List<Project> briefProjects = new java.util.ArrayList<>();
            for (Project proj : projects) {
                ItemVisibility configured = context.visibility("PROJECT", proj.getUuid());
                boolean include;
                if (configured == ItemVisibility.INCLUDE) {
                    include = true;
                } else if (configured == ItemVisibility.EXCLUDE) {
                    include = false;
                } else {
                    include = proj.isFeatured();
                }
                if (include) {
                    briefProjects.add(proj);
                } else if (proj.isVisible()) {
                    briefExcludedPublic.add(proj.getUuid());
                }
            }
            if (briefProjects.size() > 6) {
                for (Project dropped : briefProjects.subList(6, briefProjects.size())) {
                    if (dropped.isVisible()) {
                        briefExcludedPublic.add(dropped.getUuid());
                    }
                }
                briefProjects = new java.util.ArrayList<>(briefProjects.subList(0, 6));
            }
            projects = briefProjects;
            String seeMoreBase = publicBaseUrl == null ? "" : publicBaseUrl.trim().replaceAll("/+$", "");
            if (!briefExcludedPublic.isEmpty() && !seeMoreBase.isEmpty()) {
                seeMoreProjectsUrl = seeMoreBase + "/" + owner.getSlug() + "/projects";
                seeMoreProjectsCount = briefExcludedPublic.size();
            }
        }
        // K2: visible-only additional projects, gated on the projects
        // section resolved from the presentation context (OWNER-only path).
        List<AdditionalProject> additionalProjects = prefs.projects()
                ? additionalProjectRepository.findByUserAndVisibleTrueOrderByDisplayOrderAsc(owner)
                : List.of();
        List<Qualification> qualifications = selectWithPresentation(
                qualificationRepository.findByUserOrderByCompletionYearDescStartYearDesc(owner),
                prefs.qualifications(), "qualifications", "QUALIFICATION",
                Qualification::getUuid, Qualification::isVisible, context);

        List<Skill> skills = prefs.skills()
                ? owner.getUserSkills().stream()
                        .filter(userSkill -> ItemVisibilityResolver.include(
                                context, "USERSKILL", userSkill.getUuid(), userSkill.isVisible()))
                        .map(userSkill -> {
                            Skill globalSkill = userSkill.getSkill();
                            Skill exportSkill = new Skill();
                            exportSkill.setName(globalSkill.getName());
                            exportSkill.setCategory(globalSkill.getCategory());
                            exportSkill.setIcon(globalSkill.getIcon());
                            exportSkill.setLevel(userSkill.getLevel());
                            exportSkill.setDescription(userSkill.getDescription());
                            exportSkill.setVisible(userSkill.isVisible());
                            return exportSkill;
                        })
                        .collect(Collectors.toList())
                : List.of();

        List<Testimonial> testimonials = prefs.testimonials()
                ? owner.getTestimonials().stream()
                        .filter(testimonial -> ItemVisibilityResolver.include(
                                context, "TESTIMONIAL", testimonial.getUuid(), testimonial.isVisible()))
                        .collect(Collectors.toList())
                : List.of();

        String contactEmail;
        if (!prefs.contact()) {
            contactEmail = "";
        } else {
            contactEmail = profile.getPublicEmail() != null && !profile.getPublicEmail().isBlank()
                    ? profile.getPublicEmail()
                    : owner.getEmail();
        }

        return new PortfolioData(
                profile, experiences, qualifications, projects, skills, testimonials,
                contactEmail, prefs.summary(), prefs.contact(), prefs.mode(),
                owner.getProfileImageUrl(), profile.getCoverLetterTemplate(), prefs.coverLetterMode(),
                additionalProjects, seeMoreProjectsUrl, seeMoreProjectsCount);
    }

    /** Applies section toggle AND tri-state item resolution (D1/D2/D3). */
    private <T> List<T> selectWithPresentation(List<T> items, boolean sectionEnabled,
            String sectionName, String itemType, java.util.function.Function<T, java.util.UUID> uuidOf,
            java.util.function.Function<T, Boolean> visibleOf, PresentationContext context) {
        if (!sectionEnabled) {
            log.debug("Export section '{}' disabled by presentation config", sectionName);
            return List.of();
        }
        return items.stream()
                .filter(item -> ItemVisibilityResolver.include(context, itemType, uuidOf.apply(item),
                        Boolean.TRUE.equals(visibleOf.apply(item))))
                .collect(Collectors.toList());
    }

    /**
     * Loads the owner's {@code export.*} UserSetting overrides. Read via the
     * repository (not the lazy {@code user.getUserSettings()} collection) so
     * the owner may be a freshly fetched, settings-uninitialized entity.
     * Missing, partial or malformed values fall back to the safe defaults
     * inside {@link ExportPreferences#fromUserSettings(Map)}.
     */
    private Map<String, String> loadExportSettingOverrides(User owner) {
        return userSettingRepository.findByUser(owner).stream()
                .filter(setting -> setting.getName() != null
                        && (ExportPreferences.MODE_SETTING.equals(setting.getName())
                                || ExportPreferences.PUBLIC_MODE_SETTING.equals(setting.getName())
                                || setting.getName().startsWith(ExportPreferences.SECTION_PREFIX)
                                || ExportPreferences.COVER_LETTER_MODE_SETTING.equals(setting.getName())
                                || ExportPreferences.PUBLIC_COVER_LETTER_MODE_SETTING.equals(setting.getName())))
                .collect(Collectors.toMap(UserSetting::getName, UserSetting::getValue));
    }

    /**
     * Applies one section's selection rules: the owner's toggle (empty list
     * when disabled) and, for PUBLIC exports, the per-item visibility
     * filter the public portfolio pages apply (PRV-1).
     */
    private <T> List<T> selectSection(List<T> items, boolean sectionEnabled,
            boolean publicView, String sectionName, java.util.function.Function<T, Boolean> visibilityOf) {
        Stream<T> stream = items.stream();
        if (!sectionEnabled) {
            log.debug("Export section '{}' disabled by owner preference", sectionName);
            return List.of();
        }
        if (publicView) {
            List<T> visible = stream.filter(item -> Boolean.TRUE.equals(visibilityOf.apply(item)))
                    .collect(Collectors.toList());
            int hidden = items.size() - visible.size();
            if (hidden > 0) {
                log.info("PRV-1 public export filtering: {} hidden {} item(s) excluded", hidden, sectionName);
            }
            return visible;
        }
        return stream.collect(Collectors.toList());
    }
}
