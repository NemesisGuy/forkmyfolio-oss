package com.forkmyfolio.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.forkmyfolio.model.Experience;
import com.forkmyfolio.model.PortfolioProfile;
import com.forkmyfolio.model.PresentationSectionConfig;
import com.forkmyfolio.model.Project;
import com.forkmyfolio.model.Qualification;
import com.forkmyfolio.model.Skill;
import com.forkmyfolio.model.Testimonial;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.UserSkill;
import com.forkmyfolio.model.enums.ExportVisibility;
import com.forkmyfolio.model.enums.SkillLevel;
import com.forkmyfolio.repository.ExperienceRepository;
import com.forkmyfolio.repository.PresentationSectionConfigRepository;
import com.forkmyfolio.repository.ProjectRepository;
import com.forkmyfolio.repository.QualificationRepository;
import com.forkmyfolio.repository.SkillRepository;
import com.forkmyfolio.repository.TestimonialRepository;
import com.forkmyfolio.repository.UserRepository;
import com.forkmyfolio.repository.UserSkillRepository;
import com.forkmyfolio.service.PortfolioService;
import com.forkmyfolio.service.impl.MarkdownGenerationService;
import com.forkmyfolio.service.impl.PdfGenerationService;
import com.forkmyfolio.service.pdf.PresentationContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 1 migration safety: seeded INHERIT/INCLUDE defaults must leave every
 * existing export byte-for-byte unchanged; malformed config fails open.
 */
public class PresentationMigrationIntegrationTest extends AbstractMySqlIntegrationTest {

    private static final String PASSWORD = "Password123!";

    @Autowired private UserRepository userRepository;
    @Autowired private ExperienceRepository experienceRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private QualificationRepository qualificationRepository;
    @Autowired private SkillRepository skillRepository;
    @Autowired private UserSkillRepository userSkillRepository;
    @Autowired private TestimonialRepository testimonialRepository;
    @Autowired private PresentationSectionConfigRepository sectionRepository;
    @Autowired private PdfGenerationService pdfGenerationService;
    @Autowired private MarkdownGenerationService markdownGenerationService;
    @Autowired private PortfolioService portfolioService;

    private String slug;
    private String jwt;
    private User owner;

    @BeforeEach
    void seedRichOwner() throws Exception {
        String suffix = runSuffix();
        String email = "migration-owner-" + suffix + "@example.com";
        slug = "migration-owner-" + suffix;
        owner = seedUser(email, slug, true);

        Experience exp = new Experience();
        exp.setUser(owner);
        exp.setJobTitle("Migration Engineer " + suffix);
        exp.setCompanyName("Legacy Corp");
        exp.setStartDate(LocalDate.of(2019, 1, 1));
        exp.setDescription("Description that must survive unchanged");
        exp.setDisplayOrder(0);
        exp.setVisible(true);
        experienceRepository.save(exp);

        Project project = new Project();
        project.setUser(owner);
        project.setTitle("Migration Project " + suffix);
        project.setDescription("Project description");
        project.setDisplayOrder(0);
        project.setVisible(true);
        projectRepository.save(project);

        Qualification qual = new Qualification();
        qual.setUser(owner);
        qual.setQualificationName("Migration Degree " + suffix);
        qual.setInstitutionName("Legacy University");
        qual.setCompletionYear(2018);
        qual.setVisible(true);
        qualificationRepository.save(qual);

        Skill skill = new Skill();
        skill.setName("MigrationSkill-" + suffix);
        skill.setCategory("Testing");
        skillRepository.save(skill);
        UserSkill userSkill = new UserSkill();
        userSkill.setUser(owner);
        userSkill.setSkill(skill);
        userSkill.setLevel(SkillLevel.ADVANCED);
        userSkill.setVisible(true);
        userSkillRepository.save(userSkill);

        Testimonial testimonial = new Testimonial();
        testimonial.setUser(owner);
        testimonial.setQuote("Migration quote " + suffix);
        testimonial.setAuthorName("Legacy Colleague");
        testimonial.setVisible(true);
        testimonialRepository.save(testimonial);

        jwt = realLogin(email, PASSWORD);
    }

    @Test
    void legacyPdfAndMarkdownExportsAreByteIdenticalWithDefaultContext() throws Exception {
        byte[] legacyPdf = download("/api/v1/portfolios/{slug}/pdf?template=classic");
        byte[] contextPdf = pdfGenerationService.generatePortfolioPdf(owner, null,
                ExportVisibility.OWNER, PresentationContext.defaults(), null, null).content();
        assertBytesEqual(normalizePdf(legacyPdf), normalizePdf(contextPdf), "PDF");

        byte[] legacyMarkdown = download("/api/v1/portfolios/{slug}/markdown");
        User freshOwner = portfolioService.getPublicPortfolioUserBySlug(slug);
        byte[] contextMarkdown = markdownGenerationService
                .generatePortfolioMarkdown(freshOwner, ExportVisibility.OWNER, PresentationContext.defaults()).content();
        assertBytesEqual(legacyMarkdown, contextMarkdown, "Markdown");
    }

    @Test
    void newUserGetsSafeDefaultsAndMalformedConfigFailsOpen() throws Exception {
        String suffix = runSuffix();
        User fresh = seedUser("migration-fresh-" + suffix + "@example.com",
                "migration-fresh-" + suffix, true);
        JsonNode config = objectMapper.readTree(mockMvc.perform(get("/api/v1/me/presentation")
                        .header("Authorization", "Bearer " + realLogin(fresh.getEmail(), PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data");
        assertThat(config.path("formats").path("FULL").path("sections").size()).isEqualTo(7);
        assertThat(config.path("items").size()).isZero();

        PresentationSectionConfig corrupt = new PresentationSectionConfig();
        corrupt.setUserId(fresh.getId());
        corrupt.setFormat("FULL");
        corrupt.setSectionKey("unknown-section");
        corrupt.setInclusion("EXCLUDE");
        corrupt.setSortOrder(0);
        sectionRepository.save(corrupt);

        JsonNode afterCorruption = objectMapper.readTree(mockMvc.perform(get("/api/v1/me/presentation")
                        .header("Authorization", "Bearer " + realLogin(fresh.getEmail(), PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data");
        assertThat(afterCorruption.path("formats").path("FULL").path("sections").size()).isEqualTo(7);
    }

    private byte[] download(String urlTemplate) throws Exception {
        MvcResult result = mockMvc.perform(get(urlTemplate, slug)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsByteArray();
    }

    /**
     * PDF info dictionaries and trailer IDs carry wall-clock timestamps; those
     * are the ONLY volatile bytes. Normalising them keeps the assertion about
     * every rendered/content byte while remaining deterministic across runs.
     */
    private static byte[] normalizePdf(byte[] pdf) {
        String text = new String(pdf, java.nio.charset.StandardCharsets.ISO_8859_1);
        text = text.replaceAll("D:\\d{14}", "D:NORMALIZED");
        text = text.replaceAll("[0-9A-Fa-f]{32}", "NORMALIZEDHEX");
        // OpenPDF assigns a random 6-letter subset prefix to each embedded font.
        text = text.replaceAll("[A-Z]{6}\\+", "SUBSET+");
        return text.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private static void assertBytesEqual(byte[] expected, byte[] actual, String label) {
        int limit = Math.min(expected.length, actual.length);
        for (int i = 0; i < limit; i++) {
            if (expected[i] != actual[i]) {
                int from = Math.max(0, i - 60);
                int to = Math.min(limit, i + 60);
                throw new AssertionError(label + " differs at byte " + i + " (lengths "
                        + expected.length + "/" + actual.length + ")\nexpected: "
                        + new String(expected, from, to - from, java.nio.charset.StandardCharsets.ISO_8859_1)
                        + "\nactual:   "
                        + new String(actual, from, to - from, java.nio.charset.StandardCharsets.ISO_8859_1));
            }
        }
        assertThat(actual).hasSameSizeAs(expected);
    }
}
