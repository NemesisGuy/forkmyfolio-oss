package com.forkmyfolio.service.impl;

import com.forkmyfolio.model.*;
import com.forkmyfolio.model.enums.ExportVisibility;
import com.forkmyfolio.service.pdf.PortfolioData;
import com.forkmyfolio.service.pdf.PresentationContext;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MarkdownGenerationService {

    private static final Logger log = LoggerFactory.getLogger(MarkdownGenerationService.class);

    //<editor-fold desc="Dependencies">
    // Phase 8 (PRV-1): content selection is centralized in the shared
    // ExportContentService; this service only renders the Markdown text.
    private final ExportContentService exportContentService;
    //</editor-fold>

    /**
     * Generates a portfolio in Markdown format for a specific user.
     *
     * @param user       The User entity for whom the portfolio is being generated.
     * @param visibility Phase 8 (PRV-1): the visibility contract for content
     *                   selection — PUBLIC mirrors the public portfolio pages'
     *                   filters (guests and non-owner requesters), OWNER includes
     *                   the owner's own non-public content. Resolved by the
     *                   controller; never derived here.
     * @return A MarkdownFile record containing the byte content and suggested filename.
     */
    @Transactional(readOnly = true)
    public MarkdownFile generatePortfolioMarkdown(User user, ExportVisibility visibility) {
        log.info("Starting Markdown generation process for user '{}' [visibility={}]", user.getSlug(), visibility);

        // Phase 8 (PRV-1): ALL content selection is delegated to the shared
        // ExportContentService — identical visibility rules to the PDF
        // pipeline, so the two formats can never drift.
        PortfolioData portfolioData = exportContentService.buildExportData(user, visibility);

        log.info("Generating Markdown for user: {}", user.getEmail());

        // 2. Build the Markdown string
        String markdownContent = buildMarkdown(portfolioData);

        // 3. Create the file record
        String filename = String.format("%s%s-Portfolio-%s.md",
                user.getFirstName(),
                user.getLastName(),
                LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        );

        log.info("Markdown generation complete. Final content length: {} characters.", markdownContent.length());
        return new MarkdownFile(markdownContent.getBytes(StandardCharsets.UTF_8), filename);
    }

    /**
     * Phase 1: matching overload carrying an owner-resolved presentation
     * context. PUBLIC exports (and default contexts) use the untouched path
     * below — owner presentation config is never applied to public output.
     */
    @Transactional(readOnly = true)
    public MarkdownFile generatePortfolioMarkdown(User user, ExportVisibility visibility,
            PresentationContext context) {
        log.info("Starting Markdown generation process for user '{}' [visibility={}, format={}]",
                user.getSlug(), visibility, context == null ? "n/a" : context.format());

        PortfolioData portfolioData = exportContentService.buildExportData(user, visibility, context);
        String markdownContent = buildMarkdown(portfolioData,
                context == null || context.isDefault() ? null : context.effectiveSectionOrder());
        String filename = String.format("%s%s-Portfolio-%s.md",
                user.getFirstName(), user.getLastName(),
                LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE));
        log.info("Markdown generation complete. Final content length: {} characters.", markdownContent.length());
        return new MarkdownFile(markdownContent.getBytes(StandardCharsets.UTF_8), filename);
    }

    private String buildMarkdown(PortfolioData data) {
        return buildMarkdown(data, null);
    }

    /**
     * Renders body sections in the requested order. With a null/canonical
     * order the emitted bytes are identical to the historical builder.
     */
    private String buildMarkdown(PortfolioData data, List<String> sectionOrder) {
        StringBuilder md = new StringBuilder();
        PortfolioProfile profile = data.profile();
        User user = profile.getUser();
        boolean brief = data.exportMode() == com.forkmyfolio.model.enums.ExportMode.BRIEF;

        // --- Header (contact stays here; see D7) ---
        md.append("# ").append(user.getFirstName()).append(" ").append(user.getLastName()).append("\n");
        if (profile.getHeadline() != null && !profile.getHeadline().isBlank()) {
            md.append("> ").append(profile.getHeadline()).append("\n\n");
        }
        appendContactInfo(md, data);
        md.append("\n---\n\n");

        List<String> sections = sectionOrder == null || sectionOrder.isEmpty()
                ? PresentationContext.CANONICAL_SECTION_ORDER
                : sectionOrder;
        for (String key : sections) {
            switch (key) {
                case "summary" -> {
                    if (data.includeSummary() && profile.getSummary() != null && !profile.getSummary().isBlank()) {
                        md.append("## 📖 About Me\n\n");
                        md.append(profile.getSummary()).append("\n\n---\n\n");
                    }
                }
                case "experience" -> {
                    if (!data.experiences().isEmpty()) {
                        md.append("## 💼 Experience\n\n");
                        data.experiences().forEach(exp -> appendExperience(md, exp, brief));
                        md.append("---\n\n");
                    }
                }
                case "projects" -> {
                    boolean hasAdditional = data.additionalProjects() != null
                            && !data.additionalProjects().isEmpty();
                    if (!data.projects().isEmpty() || hasAdditional) {
                        md.append("## 🚀 Projects\n\n");
                        data.projects().forEach(proj -> appendProject(md, proj, brief));
                        if (hasAdditional) {
                            appendAdditionalProjects(md, data.additionalProjects());
                        }
                        if (data.hasSeeMoreProjects()) {
                            md.append("- **[").append(data.seeMoreProjectsLabel()).append("](")
                                    .append(data.seeMoreProjectsUrl()).append(")**\n\n");
                        }
                        md.append("---\n\n");
                    }
                }
                case "skills" -> {
                    if (!data.skills().isEmpty()) {
                        md.append("## 🛠️ Skills & Technologies\n\n");
                        appendSkills(md, data.skills());
                        md.append("---\n\n");
                    }
                }
                case "qualifications" -> {
                    if (!data.qualifications().isEmpty()) {
                        md.append("## 🎓 Qualifications & Education\n\n");
                        data.qualifications().forEach(qual -> appendQualification(md, qual, brief));
                        md.append("---\n\n");
                    }
                }
                case "testimonials" -> {
                    if (!data.testimonials().isEmpty()) {
                        md.append("## 💬 Testimonials\n\n");
                        List<Testimonial> testimonials = brief
                                ? data.testimonials().stream().limit(3).collect(Collectors.toList())
                                : data.testimonials();
                        testimonials.forEach(testimonial -> appendTestimonial(md, testimonial));
                        md.append("---\n\n");
                    }
                }
                // "contact" is already in the header; unknown keys are ignored.
                default -> {
                }
            }
        }

        // --- Cover Letter (Phase 0.19): always last ---
        if (data.includeCoverLetter()) {
            md.append("## ✉️ Cover Letter\n\n");
            md.append(data.coverLetterTemplate().trim()).append("\n\n---\n\n");
        }
        return md.toString();
    }

    private void appendContactInfo(StringBuilder md, PortfolioData data) {
        // Phase 8 (PRV-1): the email shown is the export data's contact email —
        // the profile's PUBLIC email (never the account login email) for
        // public downloads; owner exports may fall back to their own account
        // email via the selection engine. Phone remains intentionally
        // excluded (commented out historically).
        // Phase 8.3: the whole contact block honours the owner's contact
        // toggle (includeContact).
        if (!data.includeContact()) {
            return;
        }
        if (data.contactEmail() != null && !data.contactEmail().isBlank()) {
            md.append("📧 ").append(data.contactEmail());
        }
        PortfolioProfile profile = data.profile();
        if (profile.getWebsiteUrl() != null && !profile.getWebsiteUrl().isBlank()) {
            md.append(" | 🌐 [Website](").append(profile.getWebsiteUrl()).append(")");
        }
        if (profile.getLinkedinUrl() != null && !profile.getLinkedinUrl().isBlank()) {
            md.append(" | 💼 [LinkedIn](").append(profile.getLinkedinUrl()).append(")");
        }
        if (profile.getGithubUrl() != null && !profile.getGithubUrl().isBlank()) {
            md.append(" | 💻 [GitHub](").append(profile.getGithubUrl()).append(")");
        }
        md.append("\n");
    }

    /**
     * Phase 8.3: in BRIEF mode the long-form description is omitted and the
     * achievement list is capped at three — a concise resume, reusing
     * existing data only (nothing invented or rewritten).
     */
    private void appendExperience(StringBuilder md, Experience exp, boolean brief) {
        md.append("### ").append(exp.getJobTitle()).append("\n");
        md.append("**").append(exp.getCompanyName()).append("**");
        if (exp.getLocation() != null && !exp.getLocation().isBlank()) {
            md.append(" | ").append(exp.getLocation());
        }
        md.append("\n\n");

        String startDate = exp.getStartDate().format(DateTimeFormatter.ofPattern("MMM yyyy"));
        String endDate = exp.getEndDate() != null ? exp.getEndDate().format(DateTimeFormatter.ofPattern("MMM yyyy")) : "Present";
        md.append("*").append(startDate).append(" - ").append(endDate).append("*\n\n");

        if (!brief && exp.getDescription() != null && !exp.getDescription().isBlank()) {
            md.append(exp.getDescription().replaceAll("\\r\\n|\\r|\\n", "\n> ")).append("\n\n");
        }

        if (exp.getAchievements() != null && !exp.getAchievements().isBlank()) {
            List<String> achievements = Arrays.stream(exp.getAchievements().split("\\r?\\n"))
                    .map(String::trim)
                    .filter(line -> !line.isBlank())
                    .collect(Collectors.toList());
            if (brief) {
                achievements = achievements.stream().limit(3).collect(Collectors.toList());
            }
            if (!achievements.isEmpty()) {
                md.append("**Key Achievements:**\n");
                for (String achievement : achievements) {
                    md.append("- ").append(achievement).append("\n");
                }
                md.append("\n");
            }
        }

        if (exp.getSkills() != null && !exp.getSkills().isEmpty()) {
            String skills = exp.getSkills().stream().map(Skill::getName).collect(Collectors.joining(", "));
            md.append("**Skills:** ").append(skills).append("\n\n");
        }
    }

    /**
     * Phase 8.3: in BRIEF mode the long-form description is omitted and the
     * key-feature list is capped at three.
     */
    private void appendProject(StringBuilder md, Project proj, boolean brief) {
        md.append("### ").append(proj.getTitle()).append("\n\n");
        if (!brief && proj.getDescription() != null && !proj.getDescription().isBlank()) {
            md.append(proj.getDescription()).append("\n\n");
        }

        if (proj.getRepoUrl() != null && !proj.getRepoUrl().isBlank()) {
            md.append("- **Repository:** [").append(proj.getRepoUrl()).append("](").append(proj.getRepoUrl()).append(")\n");
        }
        if (proj.getLiveUrl() != null && !proj.getLiveUrl().isBlank()) {
            md.append("- **Live Demo:** [").append(proj.getLiveUrl()).append("](").append(proj.getLiveUrl()).append(")\n");
        }
        if (proj.getBlogPostUrl() != null && !proj.getBlogPostUrl().isBlank()) {
            md.append("- **Write-up:** [").append(proj.getBlogPostUrl()).append("](").append(proj.getBlogPostUrl()).append(")\n");
        }
        // §27f attribute facts (only present fields render).
        if (proj.getStatus() != null) {
            md.append("- **Status:** ").append(prettyEnumName(proj.getStatus().name())).append("\n");
        }
        String period = formatPeriod(proj.getStartedAt(), proj.getEndedAt());
        if (period != null) {
            md.append("- **Period:** ").append(period).append("\n");
        }
        if (proj.getLicenseType() != null) {
            md.append("- **License:** ").append(prettyEnumName(proj.getLicenseType().name())).append("\n");
        }
        if (proj.getOwnershipType() != null) {
            md.append("- **Ownership:** ").append(prettyEnumName(proj.getOwnershipType().name())).append("\n");
        }
        if (proj.getActiveUsers() != null && !proj.getActiveUsers().isBlank()) {
            md.append("- **Users:** ").append(proj.getActiveUsers().trim()).append("\n");
        }
        if (proj.getTestCount() != null) {
            md.append("- **Tests:** ").append(proj.getTestCount()).append("\n");
        }
        if (proj.getCoveragePercent() != null) {
            md.append("- **Coverage:** ").append(proj.getCoveragePercent()).append("%\n");
        }
        if (proj.getPerformanceNote() != null && !proj.getPerformanceNote().isBlank()) {
            md.append("- **Performance:** ").append(proj.getPerformanceNote().trim()).append("\n");
        }
        String archStyles = prettyStyleLabels(proj.getArchitectureStyles());
        if (archStyles != null) {
            md.append("- **Architecture:** ").append(archStyles);
            if (proj.getArchitectureNote() != null && !proj.getArchitectureNote().isBlank()) {
                md.append(" — ").append(proj.getArchitectureNote().trim());
            }
            md.append("\n");
        } else if (proj.getArchitectureNote() != null && !proj.getArchitectureNote().isBlank()) {
            md.append("- **Architecture:** ").append(proj.getArchitectureNote().trim()).append("\n");
        }
        // Phase 7.4 (§6): structured key features (display order preserved);
        // only emitted when present - legacy projects with Markdown bullets
        // embedded in the description keep rendering those via the description.
        if (proj.getKeyFeatures() != null && !proj.getKeyFeatures().isEmpty()) {
            List<KeyFeature> features = brief
                    ? proj.getKeyFeatures().stream().limit(3).collect(Collectors.toList())
                    : proj.getKeyFeatures();
            md.append("- **Key Features:**\n");
            for (KeyFeature feature : features) {
                md.append("  - ").append(feature.getValue()).append("\n");
            }
        }
        md.append("\n");

        if (proj.getSkills() != null && !proj.getSkills().isEmpty()) {
            String skills = proj.getSkills().stream().map(Skill::getName).collect(Collectors.joining(" | "));
            md.append("**Technologies:** ").append(skills).append("\n\n");
        }
    }

    /**
     * K2 (§26b): compact additional-projects bullets under Projects —
     * {@code - **Name** — summary (tech) · [Live](url) · [Repo](url)},
     * omitting any missing part. Never renders when the list is empty.
     */
    private void appendAdditionalProjects(StringBuilder md, List<AdditionalProject> additionalProjects) {
        md.append("### Additional projects\n\n");
        for (AdditionalProject project : additionalProjects) {
            if (project == null || project.getName() == null || project.getName().isBlank()) {
                continue;
            }
            md.append("- **").append(project.getName()).append("**");
            if (project.getSummary() != null && !project.getSummary().isBlank()) {
                md.append(" — ").append(project.getSummary().trim());
            }
            if (project.getTechStack() != null && !project.getTechStack().isBlank()) {
                md.append(" (").append(project.getTechStack().trim()).append(")");
            }
            if (project.getLiveUrl() != null && !project.getLiveUrl().isBlank()) {
                md.append(" · [Live](").append(project.getLiveUrl().trim()).append(")");
            }
            if (project.getRepoUrl() != null && !project.getRepoUrl().isBlank()) {
                md.append(" · [Repo](").append(project.getRepoUrl().trim()).append(")");
            }
            if (project.getBlogPostUrl() != null && !project.getBlogPostUrl().isBlank()) {
                md.append(" · [Write-up](").append(project.getBlogPostUrl().trim()).append(")");
            }
            String addlFacts = additionalFactsSuffix(project);
            if (addlFacts != null) {
                md.append(" · ").append(addlFacts);
            }
            md.append("\n");
        }
        md.append("\n");
    }

    /** §27f: compact facts suffix for additional-project bullets, or null. */
    private String additionalFactsSuffix(AdditionalProject project) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (project.getStatus() != null) {
            parts.add(prettyEnumName(project.getStatus().name()));
        }
        String period = formatPeriod(project.getStartedAt(), project.getEndedAt());
        if (period != null) {
            parts.add(period);
        }
        if (project.getLicenseType() != null) {
            parts.add("License: " + prettyEnumName(project.getLicenseType().name()));
        }
        if (project.getOwnershipType() != null) {
            parts.add(prettyEnumName(project.getOwnershipType().name()) + " project");
        }
        if (project.getActiveUsers() != null && !project.getActiveUsers().isBlank()) {
            parts.add(project.getActiveUsers().trim() + " users");
        }
        if (project.getTestCount() != null) {
            parts.add(project.getTestCount() + " tests");
        }
        if (project.getCoveragePercent() != null) {
            parts.add(project.getCoveragePercent() + "% coverage");
        }
        if (project.getPerformanceNote() != null && !project.getPerformanceNote().isBlank()) {
            parts.add(project.getPerformanceNote().trim());
        }
        String addlStyles = prettyStyleLabels(project.getArchitectureStyles());
        if (addlStyles != null) {
            parts.add(addlStyles);
        }
        if (project.getArchitectureNote() != null && !project.getArchitectureNote().isBlank()) {
            parts.add(project.getArchitectureNote().trim());
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    static String formatPeriod(java.time.LocalDate start, java.time.LocalDate end) {
        if (start == null && end == null) {
            return null;
        }
        java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter
                .ofPattern("MMM yyyy", java.util.Locale.ENGLISH);
        if (start != null && end != null) {
            return start.format(fmt) + " – " + end.format(fmt);
        }
        return start != null ? start.format(fmt) + " – Present" : "Until " + end.format(fmt);
    }

    /** §27h: comma-joined style names → pretty labels joined by ", ", or null. */
    static String prettyStyleLabels(String csv) {
        if (csv == null || csv.isBlank()) {
            return null;
        }
        java.util.List<String> labels = new java.util.ArrayList<>();
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                labels.add(prettyEnumName(trimmed));
            }
        }
        return labels.isEmpty() ? null : String.join(", ", labels);
    }

    static String prettyEnumName(String name) {
        // Acronym licenses must not become "Mit"/"Bsd".
        return switch (name) {
            case "MIT" -> "MIT";
            case "APACHE_2" -> "Apache 2.0";
            case "GPL_V3" -> "GPL-3.0";
            case "BSD" -> "BSD";
            case "ISC" -> "ISC";
            case "CLIENT_SERVER" -> "Client-server";
            case "SERVICE_ORIENTED" -> "Service-oriented";
            case "EVENT_DRIVEN" -> "Event-driven";
            case "ASYNC" -> "Async";
            case "REALTIME" -> "Real-time";
            default -> {
                String compact = name.replace('_', ' ');
                yield compact.isEmpty() ? compact
                        : compact.substring(0, 1).toUpperCase(java.util.Locale.ENGLISH)
                                + compact.substring(1).toLowerCase(java.util.Locale.ENGLISH);
            }
        };
    }

    private void appendSkills(StringBuilder md, List<Skill> skills) {
        // Group skills by category for better organization
        Map<String, List<Skill>> groupedSkills = skills.stream()
                .filter(s -> s.getCategory() != null && !s.getCategory().isBlank())
                .collect(Collectors.groupingBy(Skill::getCategory));

        for (Map.Entry<String, List<Skill>> entry : groupedSkills.entrySet()) {
            md.append("#### ").append(entry.getKey()).append("\n");
            String skillNames = entry.getValue().stream()
                    .map(Skill::getName)
                    .collect(Collectors.joining(", "));
            md.append(skillNames).append("\n\n");
        }

        // Add skills without a category
        List<Skill> uncategorizedSkills = skills.stream()
                .filter(s -> s.getCategory() == null || s.getCategory().isBlank())
                .toList();
        if (!uncategorizedSkills.isEmpty()) {
            md.append("#### Other Skills\n");
            String skillNames = uncategorizedSkills.stream()
                    .map(Skill::getName)
                    .collect(Collectors.joining(", "));
            md.append(skillNames).append("\n\n");
        }
    }

    /**
     * Phase 8.3: in BRIEF mode only the qualification name, institution and
     * date render (field/level/grade/credential URL omitted) so the concise
     * resume stays concise.
     */
    private void appendQualification(StringBuilder md, Qualification qual, boolean brief) {
        md.append("### ").append(qual.getQualificationName()).append("\n");

        String institution = qual.getInstitutionName();
        if (StringUtils.hasText(qual.getInstitutionWebsite())) {
            institution = String.format("[%s](%s)", institution, qual.getInstitutionWebsite());
        }
        md.append("**").append(institution).append("**\n\n");

        // Date String
        String dateString;
        if (Boolean.TRUE.equals(qual.getStillStudying())) {
            dateString = qual.getStartYear() != null ? qual.getStartYear() + " - Present" : "Present";
        } else {
            dateString = qual.getCompletionYear() != null ? String.valueOf(qual.getCompletionYear()) : "N/A";
        }
        md.append("- **Date:** ").append(dateString).append("\n");

        if (!brief) {
            if (StringUtils.hasText(qual.getFieldOfStudy())) {
                md.append("- **Field:** ").append(qual.getFieldOfStudy()).append("\n");
            }
            if (qual.getLevel() != null) {
                String level = qual.getLevel().name().charAt(0) + qual.getLevel().name().substring(1).toLowerCase();
                md.append("- **Level:** ").append(level).append("\n");
            }
            if (StringUtils.hasText(qual.getGrade())) {
                md.append("- **Grade:** ").append(qual.getGrade()).append("\n");
            }
            if (StringUtils.hasText(qual.getCredentialUrl())) {
                md.append("- **Credential:** [View Certificate](").append(qual.getCredentialUrl()).append(")\n");
            }
        }
        md.append("\n");
    }

    /**
     * Phase 8.3: testimonial rendering — quote plus author attribution
     * (author title included when present).
     */
    private void appendTestimonial(StringBuilder md, Testimonial testimonial) {
        if (testimonial == null || testimonial.getQuote() == null || testimonial.getQuote().isBlank()) {
            return;
        }
        md.append("> ").append(testimonial.getQuote().replaceAll("\\r?\\n", "\n> ")).append("\n>\n");
        String attribution = testimonial.getAuthorName() == null ? "" : testimonial.getAuthorName();
        if (testimonial.getAuthorTitle() != null && !testimonial.getAuthorTitle().isBlank()) {
            attribution += ", " + testimonial.getAuthorTitle();
        }
        if (!attribution.isBlank()) {
            md.append("> — ").append(attribution).append("\n");
        }
        md.append("\n");
    }

    public record MarkdownFile(byte[] content, String suggestedFilename) {
    }
}