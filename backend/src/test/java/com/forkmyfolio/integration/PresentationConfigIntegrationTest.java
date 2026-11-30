package com.forkmyfolio.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.forkmyfolio.model.Experience;
import com.forkmyfolio.model.User;
import com.forkmyfolio.repository.ExperienceRepository;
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
        // No row for the foreign item was persisted for EITHER user.
        assertThat(item(ownerConfig, attackerExperienceUuid).isMissingNode()).isTrue();
        assertThat(item(attackerConfig, attackerExperienceUuid).isMissingNode()).isTrue();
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
