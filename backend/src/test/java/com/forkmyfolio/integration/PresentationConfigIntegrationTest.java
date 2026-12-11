package com.forkmyfolio.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.forkmyfolio.model.Experience;
import com.forkmyfolio.model.PresentationItemVisibility;
import com.forkmyfolio.model.Project;
import com.forkmyfolio.model.Qualification;
import com.forkmyfolio.model.Skill;
import com.forkmyfolio.model.Testimonial;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.UserSkill;
import com.forkmyfolio.model.enums.SkillLevel;
import com.forkmyfolio.repository.ExperienceRepository;
import com.forkmyfolio.repository.PresentationItemVisibilityRepository;
import com.forkmyfolio.repository.ProjectRepository;
import com.forkmyfolio.repository.QualificationRepository;
import com.forkmyfolio.repository.SkillRepository;
import com.forkmyfolio.repository.TestimonialRepository;
import com.forkmyfolio.repository.UserSkillRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 1: real HTTP CRUD, format independence, cross-user isolation and IDOR. */
public class PresentationConfigIntegrationTest extends AbstractMySqlIntegrationTest {

    private static final String PASSWORD = "Password123!";

    @Autowired private ExperienceRepository experienceRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private QualificationRepository qualificationRepository;
    @Autowired private TestimonialRepository testimonialRepository;
    @Autowired private UserSkillRepository userSkillRepository;
    @Autowired private SkillRepository skillRepository;
    @Autowired private PresentationItemVisibilityRepository presentationItemVisibilityRepository;

    private User ownerUser;
    private String ownerEmail;
    private String ownerJwt;
    private String attackerJwt;
    private String ownerExperienceUuid;
    private String attackerExperienceUuid;

    @BeforeEach
    void seedOwnersAndItems() throws Exception {
        String suffix = runSuffix();
        ownerEmail = "presentation-owner-" + suffix + "@example.com";
        User owner = seedUser(ownerEmail, "presentation-owner-" + suffix, true);
        ownerUser = owner;
        User attacker = seedUser("presentation-attacker-" + suffix + "@example.com",
                "presentation-attacker-" + suffix, true);

        ownerExperienceUuid = saveExperience(owner, "Owner role " + suffix).getUuid().toString();
        attackerExperienceUuid = saveExperience(attacker, "Attacker role " + suffix).getUuid().toString();

        ownerJwt = realLogin(ownerEmail, PASSWORD);
        attackerJwt = realLogin(attacker.getEmail(), PASSWORD);
    }

    private Experience saveExperience(User owner, String title) {
        Experience experience = new Experience();
        experience.setUser(owner);
        experience.setJobTitle(title);
        experience.setCompanyName("Example Corp");
        experience.setStartDate(LocalDate.of(2020, 1, 1));
        experience.setDisplayOrder(0);
        experience.setVisible(true);
        return experienceRepository.save(experience);
    }

    private JsonNode config(String jwt) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/me/presentation")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    @Test
    void sectionAndItemConfigAreIndependentPerFormat() throws Exception {
        mockMvc.perform(put("/api/v1/me/presentation/sections")
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"format":"BRIEF","sectionKey":"testimonials","included":false,"sortOrder":6},
                                 {"format":"FULL","sectionKey":"projects","included":true,"sortOrder":0}]
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/me/presentation/items")
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"itemType":"EXPERIENCE","itemUuid":"%s","website":"INHERIT","brief":"EXCLUDE","full":"INHERIT"}]
                                """.formatted(ownerExperienceUuid)))
                .andExpect(status().isOk());

        JsonNode data = config(ownerJwt);
        assertThat(data.path("formats").path("BRIEF").path("sections").toString()).contains("testimonials");
        assertThat(section(data, "BRIEF", "testimonials").path("included").asBoolean()).isFalse();
        assertThat(section(data, "FULL", "testimonials").path("included").asBoolean()).isTrue();
        assertThat(section(data, "WEBSITE", "testimonials").path("included").asBoolean()).isTrue();

        JsonNode item = item(data, ownerExperienceUuid);
        assertThat(item.path("brief").asText()).isEqualTo("EXCLUDE");
        assertThat(item.path("full").asText()).isEqualTo("INHERIT");
        assertThat(item.path("website").asText()).isEqualTo("INHERIT");
    }

    @Test
    void crossUserItemUuidIsRejectedAndNeverVisibleToAnotherUser() throws Exception {
        // IDOR pin: the attacker's experience UUID must not be writable by the owner.
        mockMvc.perform(put("/api/v1/me/presentation/items")
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"itemType":"EXPERIENCE","itemUuid":"%s","website":"EXCLUDE","brief":"EXCLUDE","full":"EXCLUDE"}]
                                """.formatted(attackerExperienceUuid)))
                .andExpect(status().isBadRequest());

        JsonNode ownerConfig = config(ownerJwt);
        JsonNode attackerConfig = config(attackerJwt);
        // K1 union semantics: the attacker's OWN item now appears in the
        // attacker's matrix (INHERIT, no persisted row), while the owner's
        // matrix never contains the foreign item (and vice versa).
        assertThat(item(ownerConfig, attackerExperienceUuid).isMissingNode()).isTrue();
        assertThat(item(attackerConfig, attackerExperienceUuid).isMissingNode()).isFalse();
        assertThat(item(attackerConfig, attackerExperienceUuid).path("website").asText()).isEqualTo("INHERIT");
        assertThat(item(attackerConfig, ownerExperienceUuid).isMissingNode()).isTrue();

        // The real owner can still configure their own item; that row is not
        // visible to the other tenant.
        mockMvc.perform(put("/api/v1/me/presentation/items")
                        .header("Authorization", "Bearer " + attackerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"itemType":"EXPERIENCE","itemUuid":"%s","website":"EXCLUDE","brief":"EXCLUDE","full":"EXCLUDE"}]
                                """.formatted(attackerExperienceUuid)))
                .andExpect(status().isOk());
        assertThat(item(config(attackerJwt), attackerExperienceUuid).isMissingNode()).isFalse();
        assertThat(item(config(ownerJwt), attackerExperienceUuid).isMissingNode()).isTrue();
    }

    @Test
    void invalidFormatSectionAndVisibilityAreRejected() throws Exception {
        mockMvc.perform(put("/api/v1/me/presentation/sections")
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"format":"INVALID","sectionKey":"summary","included":true,"sortOrder":1}]
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/me/presentation/items")
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"itemType":"EXPERIENCE","itemUuid":"%s","website":"MAYBE","brief":"INCLUDE","full":"INCLUDE"}]
                                """.formatted(ownerExperienceUuid)))
                .andExpect(status().isBadRequest());
    }

    /** K1 (§26a): a project created after the V15 backfill has no persisted
     *  presentation row, yet must appear in the matrix with INHERIT defaults. */
    @Test
    void newlyCreatedProjectWithoutPresentationRowAppearsLabelledWithInheritDefaults() throws Exception {
        String suffix = runSuffix();
        Project project = new Project();
        project.setUser(ownerUser);
        project.setTitle("Matrix Project " + suffix);
        project.setDescription("  A brand new project created after the backfill, with a sufficiently long "
                + "description to exercise the snippet trimming in the presentation matrix.  ");
        project.setDisplayOrder(0);
        project.setVisible(true);
        project = projectRepository.save(project);

        JsonNode found = item(config(ownerJwt), project.getUuid().toString());
        assertThat(found.isMissingNode()).isFalse();
        assertThat(found.path("itemType").asText()).isEqualTo("PROJECT");
        assertThat(found.path("label").asText()).isEqualTo("Matrix Project " + suffix);
        assertThat(found.path("description").asText())
                .startsWith("A brand new project created after the backfill")
                .hasSizeLessThanOrEqualTo(120);
        assertThat(found.path("website").asText()).isEqualTo("INHERIT");
        assertThat(found.path("brief").asText()).isEqualTo("INHERIT");
        assertThat(found.path("full").asText()).isEqualTo("INHERIT");
    }

    /** K1 (§26a): every item type carries its expected label + description. */
    @Test
    void everyItemTypeHasExpectedLabelAndDescription() throws Exception {
        String suffix = runSuffix();

        Experience experience = new Experience();
        experience.setUser(ownerUser);
        experience.setJobTitle("Staff Engineer " + suffix);
        experience.setCompanyName("Matrix Corp");
        experience.setStartDate(LocalDate.of(2020, 1, 1));
        experience.setEndDate(LocalDate.of(2023, 6, 1));
        experience.setDisplayOrder(0);
        experience.setVisible(true);
        experience = experienceRepository.save(experience);

        Project project = new Project();
        project.setUser(ownerUser);
        project.setTitle("Labelled Project " + suffix);
        project.setDescription("Project description snippet source " + suffix);
        project.setDisplayOrder(1);
        project.setVisible(true);
        project = projectRepository.save(project);

        Skill skill = new Skill();
        skill.setName("MatrixSkill-" + suffix);
        skill.setCategory("Backend");
        skill = skillRepository.save(skill);
        UserSkill userSkill = new UserSkill();
        userSkill.setUser(ownerUser);
        userSkill.setSkill(skill);
        userSkill.setLevel(SkillLevel.ADVANCED);
        userSkill.setVisible(true);
        userSkill = userSkillRepository.save(userSkill);

        Qualification qualification = new Qualification();
        qualification.setUser(ownerUser);
        qualification.setQualificationName("BSc Computer Science " + suffix);
        qualification.setInstitutionName("Matrix University");
        qualification.setCompletionYear(2019);
        qualification.setVisible(true);
        qualification = qualificationRepository.save(qualification);

        Testimonial testimonial = new Testimonial();
        testimonial.setUser(ownerUser);
        testimonial.setAuthorName("Matrix Author " + suffix);
        testimonial.setQuote("A wonderfully detailed testimonial quote about working with this person " + suffix);
        testimonial.setVisible(true);
        testimonial = testimonialRepository.save(testimonial);

        JsonNode data = config(ownerJwt);

        JsonNode expItem = item(data, experience.getUuid().toString());
        assertThat(expItem.path("label").asText()).isEqualTo("Staff Engineer " + suffix);
        assertThat(expItem.path("description").asText()).contains("Matrix Corp").contains("2020").contains("2023");

        JsonNode projItem = item(data, project.getUuid().toString());
        assertThat(projItem.path("label").asText()).isEqualTo("Labelled Project " + suffix);
        assertThat(projItem.path("description").asText()).isEqualTo("Project description snippet source " + suffix);

        JsonNode skillItem = item(data, userSkill.getUuid().toString());
        assertThat(skillItem.path("itemType").asText()).isEqualTo("USERSKILL");
        assertThat(skillItem.path("label").asText()).isEqualTo("MatrixSkill-" + suffix);
        assertThat(skillItem.path("description").asText()).contains("Backend").contains("ADVANCED");

        JsonNode qualItem = item(data, qualification.getUuid().toString());
        assertThat(qualItem.path("itemType").asText()).isEqualTo("QUALIFICATION");
        assertThat(qualItem.path("label").asText()).isEqualTo("BSc Computer Science " + suffix);
        assertThat(qualItem.path("description").asText()).contains("Matrix University").contains("2019");

        JsonNode testiItem = item(data, testimonial.getUuid().toString());
        assertThat(testiItem.path("itemType").asText()).isEqualTo("TESTIMONIAL");
        assertThat(testiItem.path("label").asText()).isEqualTo("Matrix Author " + suffix);
        assertThat(testiItem.path("description").asText()).startsWith("A wonderfully detailed testimonial quote");
    }

    /** K1 (§26a): a persisted row whose entity no longer exists is excluded. */
    @Test
    void orphanPresentationRowIsExcludedFromConfig() throws Exception {
        String orphanUuid = java.util.UUID.randomUUID().toString();
        PresentationItemVisibility orphan = new PresentationItemVisibility();
        orphan.setUserId(ownerUser.getId());
        orphan.setItemType("PROJECT");
        orphan.setItemUuid(orphanUuid);
        orphan.setWebsiteVisibility("EXCLUDE");
        orphan.setBriefVisibility("EXCLUDE");
        orphan.setFullVisibility("EXCLUDE");
        presentationItemVisibilityRepository.save(orphan);

        assertThat(item(config(ownerJwt), orphanUuid).isMissingNode()).isTrue();
    }

    private static JsonNode section(JsonNode data, String format, String key) {
        for (JsonNode section : data.path("formats").path(format).path("sections")) {
            if (key.equals(section.path("sectionKey").asText())) {
                return section;
            }
        }
        throw new AssertionError("Section not found: " + format + "/" + key);
    }

    private static JsonNode item(JsonNode data, String uuid) {
        for (JsonNode item : data.path("items")) {
            if (uuid.equals(item.path("itemUuid").asText())) {
                return item;
            }
        }
        return data.path("items").path(-1); // missing node
    }
}
