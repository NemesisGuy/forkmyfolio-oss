package com.forkmyfolio.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * K2 (KNOWN_ISSUES §26b): additional-projects CRUD + cross-user isolation,
 * export behaviour (Brief/Full/PUBLIC, hidden excluded), the public
 * portfolio aggregate, and backup round-trip / legacy-null restore.
 */
public class AdditionalProjectIntegrationTest extends AbstractMySqlIntegrationTest {

    private static final String PASSWORD = "Password123!";
    private static final String BASE = "/api/v1/me/additional-projects";

    private String ownerEmail;
    private String ownerSlug;
    private String ownerJwt;
    private String attackerJwt;
    private String suffix;

    @BeforeEach
    void seedUsers() throws Exception {
        suffix = runSuffix();
        ownerEmail = "addl-owner-" + suffix + "@example.com";
        ownerSlug = "addl-owner-" + suffix;
        seedUser(ownerEmail, ownerSlug, true);
        var attacker = seedUser("addl-attacker-" + suffix + "@example.com",
                "addl-attacker-" + suffix, true);
        ownerJwt = realLogin(ownerEmail, PASSWORD);
        attackerJwt = realLogin(attacker.getEmail(), PASSWORD);
    }

    private JsonNode create(String jwt, String name, boolean visible, int displayOrder) throws Exception {
        String body = """
                {"name": "%s", "summary": "Summary of %s", "techStack": "Java, Docker",
                 "liveUrl": "https://example.com/%s", "repoUrl": "https://github.com/example/%s",
                 "blogPostUrl": "https://blog.example.com/%s",
                 "visible": %s, "displayOrder": %d}
                """.formatted(name, name, name.replace(' ', '-'), name.replace(' ', '-'),
                        name.replace(' ', '-'), visible, displayOrder);
        MvcResult result = mockMvc.perform(post(BASE)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private JsonNode list(String jwt) throws Exception {
        MvcResult result = mockMvc.perform(get(BASE).header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private static JsonNode findByName(JsonNode array, String name) {
        for (JsonNode node : array) {
            if (name.equals(node.path("name").asText())) {
                return node;
            }
        }
        return null;
    }

    @Test
    void crudAndCrossUserIsolation() throws Exception {
        String alphaName = "Alpha Additional " + suffix;
        String betaName = "Beta Additional " + suffix;

        JsonNode alpha = create(ownerJwt, alphaName, true, 2);
        String alphaUuid = alpha.path("uuid").asText();
        assertThat(alphaUuid).isNotBlank();
        assertThat(alpha.path("name").asText()).isEqualTo(alphaName);
        assertThat(alpha.path("techStack").asText()).isEqualTo("Java, Docker");
        assertThat(alpha.path("liveUrl").asText()).contains("example.com");
        // §27f: blogPostUrl round-trips create -> response.
        assertThat(alpha.path("blogPostUrl").asText()).contains("blog.example.com");
        assertThat(alpha.path("visible").asBoolean()).isTrue();
        assertThat(alpha.path("displayOrder").asInt()).isEqualTo(2);

        create(ownerJwt, betaName, true, 1);

        // List is display-ordered
        JsonNode listed = list(ownerJwt);
        assertThat(listed.get(0).path("name").asText()).isEqualTo(betaName);
        assertThat(listed.get(1).path("name").asText()).isEqualTo(alphaName);

        // GET one
        mockMvc.perform(get(BASE + "/" + alphaUuid).header("Authorization", "Bearer " + ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(alphaName));

        // Validation: blank name rejected
        mockMvc.perform(post(BASE)
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"visible\": true, \"displayOrder\": 0}"))
                .andExpect(status().isBadRequest());

        // PUT update
        MvcResult updated = mockMvc.perform(put(BASE + "/" + alphaUuid)
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "%s Updated", "summary": "Updated summary",
                                 "techStack": "Go", "liveUrl": "https://example.com/updated",
                                 "repoUrl": null, "visible": false, "displayOrder": 5}
                                """.formatted(alphaName)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode updatedData = objectMapper.readTree(updated.getResponse().getContentAsString()).path("data");
        assertThat(updatedData.path("name").asText()).isEqualTo(alphaName + " Updated");
        assertThat(updatedData.path("summary").asText()).isEqualTo("Updated summary");
        assertThat(updatedData.path("visible").asBoolean()).isFalse();
        assertThat(updatedData.path("displayOrder").asInt()).isEqualTo(5);

        // Cross-user: concealed as 404 for read/update/delete, absent from list
        mockMvc.perform(get(BASE + "/" + alphaUuid).header("Authorization", "Bearer " + attackerJwt))
                .andExpect(status().isNotFound());
        mockMvc.perform(put(BASE + "/" + alphaUuid)
                        .header("Authorization", "Bearer " + attackerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Hijacked", "visible": true, "displayOrder": 0}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(BASE + "/" + alphaUuid).header("Authorization", "Bearer " + attackerJwt))
                .andExpect(status().isNotFound());
        assertThat(list(attackerJwt)).isEmpty();

        // DELETE own -> 204, then 404
        mockMvc.perform(delete(BASE + "/" + alphaUuid).header("Authorization", "Bearer " + ownerJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(BASE + "/" + alphaUuid).header("Authorization", "Bearer " + ownerJwt))
                .andExpect(status().isNotFound());
    }

    @Test
    void exportsBriefFullAndPublic_includeVisibleOnly() throws Exception {
        String visibleName = "Export Visible AP " + suffix;
        String hiddenName = "Export Hidden AP " + suffix;
        create(ownerJwt, visibleName, true, 0);
        create(ownerJwt, hiddenName, false, 1);

        // FULL (owner)
        updateExportMode(ownerJwt, "FULL");
        String fullMd = downloadMarkdown(ownerJwt);
        assertThat(fullMd).contains(visibleName);
        assertThat(fullMd).contains("https://example.com/" + visibleName.replace(' ', '-'));
        assertThat(fullMd).contains("### Additional projects");
        assertThat(fullMd).doesNotContain(hiddenName);

        // FULL PDF (owner, classic template renders visible URLs as text)
        String pdfText = downloadPdfText(ownerJwt);
        assertThat(pdfText).contains(visibleName);
        // URL text renders visibly (may wrap across lines in extraction)
        assertThat(pdfText).contains("example.com/");
        assertThat(pdfText).doesNotContain(hiddenName);

        // BRIEF (owner)
        updateExportMode(ownerJwt, "BRIEF");
        String briefMd = downloadMarkdown(ownerJwt);
        assertThat(briefMd).contains(visibleName);
        assertThat(briefMd).contains("https://example.com/" + visibleName.replace(' ', '-'));
        assertThat(briefMd).doesNotContain(hiddenName);

        // PUBLIC (guest): visible included, hidden excluded
        String guestMd = downloadMarkdown(null);
        assertThat(guestMd).contains(visibleName);
        assertThat(guestMd).doesNotContain(hiddenName);
    }

    @Test
    void publicPortfolioDto_includesVisibleOnlyOrdered() throws Exception {
        String visibleName = "Public AP " + suffix;
        String hiddenName = "Public Hidden AP " + suffix;
        create(ownerJwt, visibleName, true, 0);
        create(ownerJwt, hiddenName, false, 1);

        MvcResult result = mockMvc.perform(get("/api/v1/portfolios/{slug}", ownerSlug))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        JsonNode additional = data.path("additionalProjects");
        assertThat(additional.isArray()).isTrue();
        assertThat(findByName(additional, visibleName)).isNotNull();
        assertThat(findByName(additional, visibleName).path("visible").asBoolean()).isTrue();
        assertThat(findByName(additional, hiddenName)).isNull();
    }

    @Test
    void backupRoundTrip_restoresAdditionalProjects_andLegacyNullLeavesRowsUntouched() throws Exception {
        String name = "Backup AP " + suffix;
        JsonNode created = create(ownerJwt, name, true, 0);
        String uuid = created.path("uuid").asText();

        String token = obtainBackupToken(ownerJwt);
        byte[] backupJson = downloadBackup(ownerJwt, token);
        JsonNode backup = objectMapper.readTree(backupJson);
        JsonNode inBackup = findByName(backup.path("data").path("additionalProjects"), name);
        assertThat(inBackup).as("backup must carry additional projects").isNotNull();
        assertThat(inBackup.path("uuid").asText()).isEqualTo(uuid);

        // Delete, then restore the backup -> the entry comes back
        mockMvc.perform(delete(BASE + "/" + uuid).header("Authorization", "Bearer " + ownerJwt))
                .andExpect(status().isNoContent());
        assertThat(findByName(list(ownerJwt), name)).isNull();

        restoreBackup(ownerJwt, token, backupJson);
        String freshJwt = realLogin(ownerEmail, PASSWORD);
        JsonNode restored = findByName(list(freshJwt), name);
        assertThat(restored).as("additional project must survive the backup round-trip").isNotNull();
        assertThat(restored.path("uuid").asText()).isEqualTo(uuid);

        // LEGACY: same backup with the additionalProjects block stripped.
        // A row created after the download must survive the restore untouched.
        byte[] legacyBytes = downloadBackup(freshJwt, obtainBackupToken(freshJwt));
        ObjectNode legacy = (ObjectNode) objectMapper.readTree(legacyBytes);
        ((ObjectNode) legacy.path("data")).remove("additionalProjects");

        String keptName = "Legacy Kept AP " + suffix;
        create(freshJwt, keptName, true, 3);

        restoreBackup(freshJwt, obtainBackupToken(freshJwt), objectMapper.writeValueAsBytes(legacy));
        String freshJwt2 = realLogin(ownerEmail, PASSWORD);
        JsonNode afterLegacy = list(freshJwt2);
        assertThat(findByName(afterLegacy, keptName))
                .as("legacy restore (null block) must leave current additional projects untouched")
                .isNotNull();
        assertThat(findByName(afterLegacy, name)).isNotNull();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void updateExportMode(String jwt, String mode) throws Exception {
        MvcResult listResult = mockMvc.perform(get("/api/v1/me/settings")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode settings = objectMapper.readTree(listResult.getResponse().getContentAsString()).path("data");
        String modeUuid = null;
        for (JsonNode setting : settings) {
            if ("export.mode".equals(setting.path("name").asText())) {
                modeUuid = setting.path("uuid").asText();
            }
        }
        assertThat(modeUuid).as("export.mode setting must exist").isNotNull();
        mockMvc.perform(put("/api/v1/me/settings")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"uuid\": \"" + modeUuid + "\", \"value\": \"" + mode + "\"}]"))
                .andExpect(status().isOk());
    }

    private String downloadMarkdown(String jwt) throws Exception {
        var request = get("/api/v1/portfolios/{slug}/markdown", ownerSlug);
        if (jwt != null) {
            request = request.header("Authorization", "Bearer " + jwt);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return result.getResponse().getContentAsString();
    }

    private String downloadPdfText(String jwt) throws Exception {
        var request = get("/api/v1/portfolios/{slug}/pdf", ownerSlug).param("template", "classic");
        if (jwt != null) {
            request = request.header("Authorization", "Bearer " + jwt);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        byte[] pdfBytes = result.getResponse().getContentAsByteArray();
        StringBuilder extracted = new StringBuilder();
        var reader = new org.openpdf.text.pdf.PdfReader(pdfBytes);
        try {
            for (int i = 1; i <= reader.getNumberOfPages(); i++) {
                extracted.append(new org.openpdf.text.pdf.parser.PdfTextExtractor(reader)
                        .getTextFromPage(i)).append('\n');
            }
        } finally {
            reader.close();
        }
        return extracted.toString();
    }

    private String obtainBackupToken(String jwt) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/verify-password")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.backupToken").isNotEmpty())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("backupToken").asText();
    }

    private byte[] downloadBackup(String jwt, String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/me/backup")
                        .header("Authorization", "Bearer " + jwt)
                        .header("X-Backup-Token", token))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsByteArray();
    }

    private void restoreBackup(String jwt, String token, byte[] backupJson) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "forkmyfolio-backup.json", "application/json", backupJson);
        mockMvc.perform(multipart("/api/v1/me/backup/restore").file(file)
                        .header("Authorization", "Bearer " + jwt)
                        .header("X-Backup-Token", token))
                .andExpect(status().isNoContent());
    }
}
