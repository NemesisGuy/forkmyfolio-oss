package com.forkmyfolio.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.forkmyfolio.model.Skill;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.enums.Role;
import com.forkmyfolio.repository.SkillRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Backup/restore flow over the REAL HTTP surface with real commit semantics
 * (NOTE: deliberately NOT @Transactional — restore/backup must see exactly
 * what production transactions see; a test-managed transaction can hide
 * committed data behind its snapshot).
 *
 * <p>
 * Password re-verification issues a short-lived backup-scoped token
 * (X-Backup-Token); without it, backup/restore is denied. Restoring a
 * downloaded backup must reproduce the user's data — and ONLY that user's
 * data (restore is scoped to the current user; other users must survive).
 */
public class BackupRestoreIntegrationTest extends AbstractMySqlIntegrationTest {

        private static final String PASSWORD = "Password123!";

        private String email;
        private String slug;
        private String jwt;
        private String projectTitle;

        @Autowired
        private SkillRepository skillRepository;

        @Autowired
        private com.forkmyfolio.repository.JobApplicationRepository jobApplicationRepository;

        @Autowired
        private com.forkmyfolio.repository.JobApplicationNoteRepository jobApplicationNoteRepository;

        @Autowired
        private com.forkmyfolio.repository.ContactMessageRepository contactMessageRepository;

        @Autowired
        private com.forkmyfolio.repository.GuestPassRepository guestPassRepository;

        @Autowired
        private com.forkmyfolio.repository.UserAnalyticsConfigRepository userAnalyticsConfigRepository;

        @Autowired
        private com.forkmyfolio.repository.AnnouncementRepository announcementRepository;

        @Autowired
        private com.forkmyfolio.repository.VisitorStatsRepository visitorStatsRepository;

        @Autowired
        private com.forkmyfolio.repository.UserRepository userRepository;

        @Autowired
        private org.springframework.cache.CacheManager cacheManager;

        @BeforeEach
        void seedUserWithContent() throws Exception {
                String suffix = runSuffix();
                email = "backup-user-" + suffix + "@example.com";
                slug = "backup-user-" + suffix;
                projectTitle = "Backup Project " + suffix;

                seedUser(email, slug, true);
                jwt = realLogin(email, PASSWORD);

                mockMvc.perform(post("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType("application/json")
                                .content("""
                                                {"title": "%s", "description": "Project saved into backup %s",
                                                 "visible": true, "displayOrder": 0, "skills": [],
                                                 "keyFeatures": ["Backup-proof feature one", "Backup-proof feature two"]}
                                                """.formatted(projectTitle, suffix)))
                                .andExpect(status().isCreated());
        }

        private String obtainBackupToken() throws Exception {
                return obtainBackupToken(jwt, PASSWORD);
        }

        /** Obtains a backup-scoped token for any logged-in user (admin flows). */
        private String obtainBackupToken(String userJwt, String password) throws Exception {
                MvcResult result = mockMvc.perform(post("/api/v1/auth/verify-password")
                                .header("Authorization", "Bearer " + userJwt)
                                .contentType("application/json")
                                .content("{\"password\":\"" + password + "\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.valid").value(true))
                                .andExpect(jsonPath("$.data.backupToken").isNotEmpty())
                                .andReturn();
                return objectMapper.readTree(result.getResponse().getContentAsString())
                                .path("data").path("backupToken").asText();
        }

        @Test
        void downloadBackup_requiresAndHonoursBackupToken() throws Exception {
                // Wrong password -> 401 (BadCredentials handle)
                mockMvc.perform(post("/api/v1/auth/verify-password")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType("application/json")
                                .content("{\"password\":\"NotTheRightOne1!\"}"))
                                .andExpect(status().isUnauthorized());

                // Download without re-verification -> 403
                mockMvc.perform(get("/api/v1/me/backup").header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isForbidden());

                // With re-verification -> the real backup JSON
                String backupToken = obtainBackupToken();
                MvcResult download = mockMvc.perform(get("/api/v1/me/backup")
                                .header("Authorization", "Bearer " + jwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isOk())
                                .andReturn();

                JsonNode backupFile = objectMapper.readTree(download.getResponse().getContentAsByteArray());
                assertThat(backupFile.path("meta").path("type").asText()).isEqualTo("user_backup");
                JsonNode portfolioData = backupFile.path("data");
                assertThat(portfolioData.isObject()).isTrue();
                assertThat(portfolioData.path("projects").isArray()).isTrue();

                boolean found = false;
                for (var node : portfolioData.path("projects")) {
                        if (projectTitle.equals(node.path("title").asText())) {
                                found = true;
                                // Phase 7.4 (§6): structured key features ride in the
                                // backup DTO in display order
                                assertThat(node.path("keyFeatures").toString())
                                                .isEqualTo("[\"Backup-proof feature one\",\"Backup-proof feature two\"]");
                        }
                }
                assertThat(found)
                                .as("the backup must contain the user's real content")
                                .isTrue();
        }

        /**
         * §27g: featured flag persists through update; mediaUrl regression pin —
         * updateProject previously never copied mediaUrl, so edits silently
         * kept the old value.
         */
        @Test
        void updateProject_persistsFeaturedAndMediaUrl() throws Exception {
                MvcResult before = mockMvc.perform(get("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andReturn();
                String uuid = null;
                for (var node : objectMapper.readTree(before.getResponse().getContentAsString()).path("data")) {
                        if (projectTitle.equals(node.path("title").asText())) {
                                uuid = node.path("uuid").asText();
                        }
                }
                assertThat(uuid).isNotBlank();

                mockMvc.perform(put("/api/v1/me/projects/" + uuid)
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"title": "%s", "description": "Updated via featured pin",
                                                 "mediaUrl": "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                                                 "featured": true, "visible": true, "displayOrder": 7,
                                                 "skills": [], "keyFeatures": []}
                                                """.formatted(projectTitle)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.featured").value(true))
                                .andExpect(jsonPath("$.data.mediaUrl").value("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));

                mockMvc.perform(get("/api/v1/me/projects/" + uuid)
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.featured").value(true))
                                .andExpect(jsonPath("$.data.mediaUrl").value("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        }

        /**
         * §27g follow-up (owner staging screenshot): the project form sent
         * "" for unset enum/date fields (status/licenseType/ownershipType/
         * startedAt) and Jackson rejected the whole PUT with 400
         * "Malformed request body". Empty strings must deserialize as null.
         */
        @Test
        void updateProject_emptyStringEnumsAndDates_areTreatedAsNull() throws Exception {
                MvcResult before = mockMvc.perform(get("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andReturn();
                String uuid = null;
                for (var node : objectMapper.readTree(before.getResponse().getContentAsString()).path("data")) {
                        if (projectTitle.equals(node.path("title").asText())) {
                                uuid = node.path("uuid").asText();
                        }
                }
                assertThat(uuid).isNotBlank();

                mockMvc.perform(put("/api/v1/me/projects/" + uuid)
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"title": "%s", "description": "Empty-string enums pin",
                                                 "status": "", "licenseType": "", "ownershipType": "",
                                                 "startedAt": "", "endedAt": "",
                                                 "visible": true, "displayOrder": 3,
                                                 "skills": [], "keyFeatures": []}
                                                """.formatted(projectTitle)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.status").doesNotExist())
                                .andExpect(jsonPath("$.data.licenseType").doesNotExist());
        }

        /**
         * §27i: architectureStyles must survive a PUT update (not just
         * create). Backend half of the round-trip pin — the frontend save
         * crash that hid behind create-echo UAT is pinned in
         * ProjectFormModal.spec (null-fields save).
         */
        @Test
        void updateProject_architectureStyles_roundTrip() throws Exception {
                MvcResult before = mockMvc.perform(get("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andReturn();
                String uuid = null;
                for (var node : objectMapper.readTree(before.getResponse().getContentAsString()).path("data")) {
                        if (projectTitle.equals(node.path("title").asText())) {
                                uuid = node.path("uuid").asText();
                        }
                }
                assertThat(uuid).isNotBlank();

                mockMvc.perform(put("/api/v1/me/projects/" + uuid)
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"title": "%s", "description": "Arch styles pin",
                                                 "architectureStyles": ["MODULAR_MONOLITH", "EVENT_DRIVEN", "KUBERNETES"],
                                                 "visible": true, "displayOrder": 3,
                                                 "skills": [], "keyFeatures": []}
                                                """.formatted(projectTitle)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.architectureStyles[0]").value("MODULAR_MONOLITH"))
                                .andExpect(jsonPath("$.data.architectureStyles[1]").value("EVENT_DRIVEN"))
                                .andExpect(jsonPath("$.data.architectureStyles[2]").value("KUBERNETES"));

                // Persisted, not just echoed: re-read via GET list.
                MvcResult after = mockMvc.perform(get("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andReturn();
                boolean found = false;
                for (var node : objectMapper.readTree(after.getResponse().getContentAsString()).path("data")) {
                        if (uuid.equals(node.path("uuid").asText())) {
                                found = true;
                                var styles = node.path("architectureStyles");
                                assertThat(styles.isArray()).isTrue();
                                assertThat(styles.size()).isEqualTo(3);
                                assertThat(styles.get(0).asText()).isEqualTo("MODULAR_MONOLITH");
                                assertThat(styles.get(2).asText()).isEqualTo("KUBERNETES");
                        }
                }
                assertThat(found).isTrue();
        }

        /**
         * §27l: normalized project images — create with images[] echoes and
         * persists (joined projection exceeds the old VARCHAR(255) cap),
         * update replaces wholesale, and legacy imageUrl-only payloads
         * still parse into the ordered list.
         */
        @Test
        void projectImages_normalizedRoundTrip_andLegacyParse() throws Exception {
                String title = "Images Project " + runSuffix();
                String longUrl = "https://cdn.example.com/" + "a".repeat(220) + ".png";
                MvcResult created = mockMvc.perform(post("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"title": "%s", "description": "Images pin",
                                                 "images": ["https://cdn.example.com/one.png", "%s", "https://cdn.example.com/three.png"],
                                                 "visible": true, "displayOrder": 7, "skills": [], "keyFeatures": []}
                                                """.formatted(title, longUrl)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.data.images[0]").value("https://cdn.example.com/one.png"))
                                .andExpect(jsonPath("$.data.images[1]").value(longUrl))
                                .andExpect(jsonPath("$.data.images[2]").value("https://cdn.example.com/three.png"))
                                .andReturn();
                var createdData = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
                String uuid = createdData.path("uuid").asText();
                assertThat(uuid).isNotBlank();
                // Legacy joined projection present and beyond the old 255 cap.
                assertThat(createdData.path("imageUrl").asText().length()).isGreaterThan(255);

                // Update replaces the list wholesale.
                mockMvc.perform(put("/api/v1/me/projects/" + uuid)
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"title": "%s", "description": "Images pin v2",
                                                 "images": ["https://cdn.example.com/replacement.png"],
                                                 "visible": true, "displayOrder": 7, "skills": [], "keyFeatures": []}
                                                """.formatted(title)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.images.length()").value(1))
                                .andExpect(jsonPath("$.data.images[0]").value("https://cdn.example.com/replacement.png"));

                // Persisted, not just echoed: re-read via GET list.
                MvcResult list = mockMvc.perform(get("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andReturn();
                boolean found = false;
                for (var node : objectMapper.readTree(list.getResponse().getContentAsString()).path("data")) {
                        if (uuid.equals(node.path("uuid").asText())) {
                                found = true;
                                assertThat(node.path("images").size()).isEqualTo(1);
                                assertThat(node.path("images").get(0).asText())
                                                .isEqualTo("https://cdn.example.com/replacement.png");
                        }
                }
                assertThat(found).isTrue();

                // Legacy clients/backups: imageUrl-only joined string parses.
                String legacyTitle = "Legacy Images " + runSuffix();
                mockMvc.perform(post("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"title": "%s", "description": "Legacy images pin",
                                                 "imageUrl": "https://cdn.example.com/a.png, https://cdn.example.com/b.png",
                                                 "visible": true, "displayOrder": 8, "skills": [], "keyFeatures": []}
                                                """.formatted(legacyTitle)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.data.images[0]").value("https://cdn.example.com/a.png"))
                                .andExpect(jsonPath("$.data.images[1]").value("https://cdn.example.com/b.png"));
        }

        /** §27l: carousel autoplay preference round-trips via its endpoint. */
        @Test
        void updateProfileCarouselAutoplay_roundTrip() throws Exception {
                mockMvc.perform(put("/api/v1/me/profile/carousel-autoplay")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"isCarouselAutoRotate\": true}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.isCarouselAutoRotate").value(true));

                mockMvc.perform(get("/api/v1/me/profile")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.isCarouselAutoRotate").value(true));
        }

        /**
         * §27m: a cold public-portfolio key hit by a concurrent burst must
         * single-flight — one assembly (MISS), the rest served from the
         * winner's cached value (HIT), all with identical bodies.
         */
        @Test
        void publicPortfolio_concurrentMiss_singleFlight() throws Exception {
                mockMvc.perform(get("/api/v1/portfolios/" + slug)).andExpect(status().isOk());
                org.springframework.cache.Cache cache = cacheManager.getCache("publicPortfolios");
                assertThat(cache).isNotNull();
                cache.evict(slug);

                int threads = 8;
                ExecutorService pool = Executors.newFixedThreadPool(threads);
                CountDownLatch start = new CountDownLatch(1);
                List<Future<String[]>> futures = new ArrayList<>();
                for (int i = 0; i < threads; i++) {
                        futures.add(pool.submit(() -> {
                                start.await();
                                var res = mockMvc.perform(get("/api/v1/portfolios/" + slug))
                                                .andReturn().getResponse();
                                return new String[] { String.valueOf(res.getStatus()),
                                                res.getHeader("X-Cache"), res.getContentAsString() };
                        }));
                }
                start.countDown();
                List<String[]> results = new ArrayList<>();
                try {
                        for (Future<String[]> f : futures) {
                                results.add(f.get(60, TimeUnit.SECONDS));
                        }
                } finally {
                        pool.shutdownNow();
                }

                assertThat(results).allSatisfy(r -> assertThat(r[0]).isEqualTo("200"));
                String body = results.get(0)[2];
                assertThat(results).allSatisfy(r -> assertThat(r[2]).isEqualTo(body));
                long misses = results.stream().filter(r -> "MISS".equals(r[1])).count();
                assertThat(misses).isLessThanOrEqualTo(2);
        }

        /**
         * §27m: public PDFs are cached under a content-hash key — first
         * request MISS, repeats HIT with identical bytes, a content edit
         * re-keys (MISS + new bytes), and the owner always BYPASSes.
         */
        @Test
        void publicPdf_cachedAndRekeyedOnEdit() throws Exception {
                // Warm the public JSON (the PDF content-hash source).
                mockMvc.perform(get("/api/v1/portfolios/" + slug)).andExpect(status().isOk());

                MvcResult first = mockMvc.perform(get("/api/v1/portfolios/" + slug + "/pdf"))
                                .andExpect(status().isOk()).andReturn();
                assertThat(first.getResponse().getHeader("X-Cache")).isEqualTo("MISS");
                byte[] firstBytes = first.getResponse().getContentAsByteArray();
                assertThat(firstBytes.length).isGreaterThan(1000);

                MvcResult second = mockMvc.perform(get("/api/v1/portfolios/" + slug + "/pdf"))
                                .andExpect(status().isOk()).andReturn();
                assertThat(second.getResponse().getHeader("X-Cache")).isEqualTo("HIT");
                assertThat(second.getResponse().getContentAsByteArray()).isEqualTo(firstBytes);

                // Edit content -> public JSON evicted -> PDF re-keys.
                MvcResult before = mockMvc.perform(get("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk()).andReturn();
                String uuid = null;
                for (var node : objectMapper.readTree(before.getResponse().getContentAsString()).path("data")) {
                        if (projectTitle.equals(node.path("title").asText())) {
                                uuid = node.path("uuid").asText();
                        }
                }
                assertThat(uuid).isNotBlank();
                String editedTitle = projectTitle + " Edited";
                mockMvc.perform(put("/api/v1/me/projects/" + uuid)
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"title": "%s", "description": "Pdf cache pin edit",
                                                 "visible": true, "displayOrder": 3,
                                                 "skills": [], "keyFeatures": []}
                                                """.formatted(editedTitle)))
                                .andExpect(status().isOk());

                mockMvc.perform(get("/api/v1/portfolios/" + slug)).andExpect(status().isOk());
                MvcResult third = mockMvc.perform(get("/api/v1/portfolios/" + slug + "/pdf"))
                                .andExpect(status().isOk()).andReturn();
                assertThat(third.getResponse().getHeader("X-Cache")).isEqualTo("MISS");
                assertThat(third.getResponse().getContentAsByteArray()).isNotEqualTo(firstBytes);

                // The owner always renders fresh (BYPASS) — hidden content included.
                MvcResult owner = mockMvc.perform(get("/api/v1/portfolios/" + slug + "/pdf")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk()).andReturn();
                assertThat(owner.getResponse().getHeader("X-Cache")).isEqualTo("BYPASS");
        }

        @Test
        void restore_roundTrip_isolatedToRestoringUser() throws Exception {
                // A second, innocent user whose data restore must NOT touch:
                // porter restore is strictly user-scoped (performRestore on the
                // authenticated user only; the admin system-restore path is the
                // only flow allowed to wipe).
                String suffix = runSuffix();
                String bystanderEmail = "backup-bystander-" + suffix + "@example.com";
                seedUser(bystanderEmail, "backup-bystander-" + suffix, true);

                String backupToken = obtainBackupToken();
                MvcResult download = mockMvc.perform(get("/api/v1/me/backup")
                                .header("Authorization", "Bearer " + jwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isOk())
                                .andReturn();
                byte[] backupJson = download.getResponse().getContentAsByteArray();

                MockMultipartFile file = new MockMultipartFile(
                                "file",
                                "forkmyfolio-backup.json",
                                "application/json",
                                backupJson);

                // Restore without re-verification -> 403
                mockMvc.perform(multipart("/api/v1/me/backup/restore").file(file)
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isForbidden());

                // Restore WITH re-verification -> 204
                mockMvc.perform(multipart("/api/v1/me/backup/restore").file(file)
                                .header("Authorization", "Bearer " + jwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isNoContent());

                // ISOLATION: the innocent bystander is untouched — their login
                // still succeeds after the restoring user's restore.
                mockMvc.perform(post("/api/v1/auth/login")
                                .contentType("application/json")
                                .content("{\"email\": \"" + bystanderEmail + "\", \"password\": \""
                                                + PASSWORD + "\"}"))
                                .andExpect(status().isOk());

                // The restoring user's data is re-imported: verify via a fresh
                // login (the restore re-creates rows; the old JWT's user id may
                // not survive the wipe-and-recreate).
                String freshJwt = realLogin(email, PASSWORD);
                MvcResult afterRestore = mockMvc.perform(get("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + freshJwt))
                                .andExpect(status().isOk())
                                .andReturn();
                assertThat(afterRestore.getResponse().getContentAsString())
                                .contains(projectTitle);

                // Phase 7.4 (§6): key features survive the export -> restore
                // round trip with original order intact (per-row uuids are
                // regenerated; the restored list must match the seeded order)
                MvcResult keyFeaturesAfterRestore = mockMvc.perform(get("/api/v1/me/projects")
                                .header("Authorization", "Bearer " + freshJwt))
                                .andExpect(status().isOk())
                                .andReturn();
                for (var node : objectMapper.readTree(keyFeaturesAfterRestore.getResponse().getContentAsString()).path("data")) {
                        if (projectTitle.equals(node.path("title").asText())) {
                                assertThat(node.path("keyFeatures").toString())
                                                .isEqualTo("[\"Backup-proof feature one\",\"Backup-proof feature two\"]");
                        }
                }
        }

        /**
         * Phase 10 (Workstream 4) round trip: per-user setting overrides and
         * per-skill visibility must survive export -> restore. Previously
         * settings were not exported at all and restore forced every skill
         * visible again.
         */
        @Test
        void restore_roundTrip_preservesSettingsAndSkillVisibility() throws Exception {
                String suffix = runSuffix();

                // 1. Add a skill to the portfolio, then hide it
                MvcResult created = mockMvc.perform(post("/api/v1/me/skills")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType("application/json")
                                .content("""
                                                {"name": "Backup Visibility Probe %s", "category": "Tool",
                                                 "level": "INTERMEDIATE", "visible": true,
                                                 "description": "Skill used to verify visibility survives restore."}
                                                """.formatted(suffix)))
                                .andExpect(status().isCreated())
                                .andReturn();
                String userSkillId = objectMapper.readTree(created.getResponse().getContentAsString())
                                .path("data").path("userSkillId").asText();

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .put("/api/v1/me/skills/" + userSkillId)
                                .header("Authorization", "Bearer " + jwt)
                                .contentType("application/json")
                                .content("""
                                                {"level": "INTERMEDIATE", "visible": false,
                                                 "description": "Skill used to verify visibility survives restore."}
                                                """))
                                .andExpect(status().isOk());

                // 2. Toggle one user setting override to "false"
                MvcResult settingsBefore = mockMvc.perform(get("/api/v1/me/settings")
                                .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andReturn();
                String settingUuid = null;
                String settingName = null;
                for (var node : objectMapper.readTree(settingsBefore.getResponse().getContentAsString()).path("data")) {
                        if ("true".equals(node.path("value").asText())) {
                                settingUuid = node.path("uuid").asText();
                                settingName = node.path("name").asText();
                                break;
                        }
                }
                assertThat(settingUuid).as("at least one setting must default to true to toggle").isNotNull();
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .put("/api/v1/me/settings")
                                .header("Authorization", "Bearer " + jwt)
                                .contentType("application/json")
                                .content("[{\"uuid\": \"" + settingUuid + "\", \"value\": \"false\"}]"))
                                .andExpect(status().isOk());

                // 3. Export the backup; the settings array must carry the override
                String backupToken = obtainBackupToken();
                MvcResult download = mockMvc.perform(get("/api/v1/me/backup")
                                .header("Authorization", "Bearer " + jwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isOk())
                                .andReturn();
                JsonNode backupFile = objectMapper.readTree(download.getResponse().getContentAsByteArray());
                JsonNode settingsInBackup = backupFile.path("data").path("settings");
                assertThat(settingsInBackup.isArray()).isTrue();
                boolean overridePresent = false;
                for (var node : settingsInBackup) {
                        if (settingName.equals(node.path("name").asText())) {
                                overridePresent = "false".equals(node.path("value").asText());
                        }
                }
                assertThat(overridePresent)
                                .as("the backup must carry the user's setting override")
                                .isTrue();

                // 4. Restore the backup
                MockMultipartFile file = new MockMultipartFile(
                                "file", "forkmyfolio-backup.json", "application/json",
                                download.getResponse().getContentAsByteArray());
                mockMvc.perform(multipart("/api/v1/me/backup/restore").file(file)
                                .header("Authorization", "Bearer " + jwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isNoContent());

                // 5. Verify after restore: skill still hidden, override still "false"
                String freshJwt = realLogin(email, PASSWORD);
                MvcResult skillsAfter = mockMvc.perform(get("/api/v1/me/skills")
                                .header("Authorization", "Bearer " + freshJwt))
                                .andExpect(status().isOk())
                                .andReturn();
                boolean hiddenSurvived = false;
                for (var node : objectMapper.readTree(skillsAfter.getResponse().getContentAsString()).path("data")) {
                        if (("Backup Visibility Probe " + suffix).equals(node.path("name").asText())) {
                                hiddenSurvived = !node.path("visible").asBoolean();
                        }
                }
                assertThat(hiddenSurvived)
                                .as("the skill hidden before the backup must still be hidden after restore")
                                .isTrue();

                MvcResult settingsAfter = mockMvc.perform(get("/api/v1/me/settings")
                                .header("Authorization", "Bearer " + freshJwt))
                                .andExpect(status().isOk())
                                .andReturn();
                boolean overrideSurvived = false;
                for (var node : objectMapper.readTree(settingsAfter.getResponse().getContentAsString()).path("data")) {
                        if (settingName.equals(node.path("name").asText())) {
                                overrideSurvived = "false".equals(node.path("value").asText());
                        }
                }
                assertThat(overrideSurvived)
                                .as("the setting override must survive the restore round trip")
                                .isTrue();
        }

        /**
         * KNOWN_ISSUES &#167;10: a system backup must carry the GLOBAL skills
         * catalogue, and a system restore must rebuild it exactly —
         * unreferenced catalogue rows, catalogue-owned metadata (category,
         * icon, description, default level) and the admin {@code visible}
         * override all survive the round trip. Legacy (pre-catalogue) backup
         * files must still restore, with the old on-demand skill recreation.
         *
         * <p>System restore is destructive by nature, so this test is
         * self-healing: it ends by restoring the very file it downloaded,
         * leaving users and the catalogue exactly as it found them.
         */
        @Test
        void systemBackup_roundTrip_preservesGlobalSkillCatalogue() throws Exception {
                String suffix = runSuffix();
                String markerName = "Phase034 Catalogue Probe " + suffix;

                // A dedicated admin for this test — self-contained auth, no
                // dependence on bootstrap credentials or on other classes.
                String adminEmail = "backup-sysadmin-" + suffix + "@example.com";
                seedUser(adminEmail, "backup-sysadmin-" + suffix, true, Role.ADMIN);

                // Backup fidelity pins (import-direction gap surfaced by the
                // §10 UAT): a known password-change timestamp and the seeded
                // account creation time must both survive the round trip —
                // otherwise the UI forces a password change after restore.
                User adminEntity = userRepository.findByEmail(adminEmail).orElseThrow();
                adminEntity.setPasswordLastChangedAt(Instant.parse("2026-11-20T10:15:30.123456Z"));
                userRepository.save(adminEntity);
                adminEntity = userRepository.findByEmail(adminEmail).orElseThrow();
                Instant originalPasswordChangedAt = adminEntity.getPasswordLastChangedAt();
                Instant originalCreatedAt = adminEntity.getCreatedAt();

                String adminJwt = realLogin(adminEmail, PASSWORD);

                // A catalogue row NO user references, carrying admin state and
                // metadata that no seed file could reconstruct after a loss.
                Skill marker = new Skill();
                marker.setName(markerName);
                marker.setCategory("QA Probes");
                marker.setIcon("icon-phase034");
                marker.setDescription("Catalogue fidelity probe for KNOWN_ISSUES §10.");
                marker.setVisible(false);
                marker.setLevel(com.forkmyfolio.model.enums.SkillLevel.EXPERT);
                skillRepository.save(marker);
                long catalogueSize = skillRepository.count();

                // 1. The download carries the whole catalogue, marker included,
                //    with every field intact.
                String backupToken = obtainBackupToken(adminJwt, PASSWORD);
                MvcResult download = mockMvc.perform(get("/api/v1/admin/backup")
                                .header("Authorization", "Bearer " + adminJwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isOk())
                                .andReturn();
                byte[] fullBackupBytes = download.getResponse().getContentAsByteArray();
                JsonNode backupFile = objectMapper.readTree(fullBackupBytes);
                JsonNode skills = backupFile.path("skills");
                assertThat(skills.isArray())
                                .as("the system backup must carry the skills catalogue")
                                .isTrue();
                assertThat(skills.size())
                                .as("the catalogue must be exported in full")
                                .isEqualTo((int) catalogueSize);
                JsonNode markerNode = null;
                for (JsonNode node : skills) {
                        if (markerName.equals(node.path("name").asText())) {
                                markerNode = node;
                        }
                }
                assertThat(markerNode)
                                .as("the unreferenced catalogue row must ride in the backup")
                                .isNotNull();
                assertThat(markerNode.path("uuid").asText()).isEqualTo(marker.getUuid().toString());
                assertThat(markerNode.path("category").asText()).isEqualTo("QA Probes");
                assertThat(markerNode.path("icon").asText()).isEqualTo("icon-phase034");
                assertThat(markerNode.path("description").asText())
                                .isEqualTo("Catalogue fidelity probe for KNOWN_ISSUES §10.");
                assertThat(markerNode.path("level").asText()).isEqualTo("EXPERT");
                assertThat(markerNode.path("visible").asBoolean())
                                .as("the admin visible override must be exported")
                                .isFalse();

                // 2. LEGACY COMPAT: the same file with the skills array
                //    stripped (the pre-§10 format) must still restore with 204.
                //    Old behaviour applies — only skills user data references
                //    come back — so the unreferenced marker stays gone.
                com.fasterxml.jackson.databind.node.ObjectNode legacyFile = objectMapper.createObjectNode();
                legacyFile.set("meta", backupFile.path("meta"));
                legacyFile.set("data", backupFile.path("data"));
                restoreSystemAsAdmin(adminJwt, objectMapper.writeValueAsBytes(legacyFile));
                assertThat(findSkillByName(markerName))
                                .as("legacy files carry no catalogue: the unreferenced marker is not resurrected")
                                .isNull();

                // 3. NEW FORMAT: restoring the full file rebuilds the
                //    catalogue exactly. Fresh auth first — the restore wiped
                //    and recreated the users, so the old JWT/token identity
                //    no longer resolves.
                String adminJwt2 = realLogin(adminEmail, PASSWORD);
                restoreSystemAsAdmin(adminJwt2, fullBackupBytes);

                Skill restored = findSkillByName(markerName);
                assertThat(restored).as("the catalogue probe must be resurrected").isNotNull();
                assertThat(restored.getUuid())
                                .as("catalogue identity must survive the round trip")
                                .isEqualTo(marker.getUuid());
                assertThat(restored.getCategory()).isEqualTo("QA Probes");
                assertThat(restored.getIcon()).isEqualTo("icon-phase034");
                assertThat(restored.getDescription())
                                .isEqualTo("Catalogue fidelity probe for KNOWN_ISSUES §10.");
                assertThat(restored.getLevel())
                                .isEqualTo(com.forkmyfolio.model.enums.SkillLevel.EXPERT);
                assertThat(restored.isVisible())
                                .as("the admin visible override must survive restore")
                                .isFalse();
                assertThat(skillRepository.count())
                                .as("catalogue size must match the pre-restore state")
                                .isEqualTo(catalogueSize);

                // Fidelity: the restored admin keeps its password-change
                // timestamp (no forced password change) and its original
                // account creation time.
                User restoredAdmin = userRepository.findByEmail(adminEmail).orElseThrow();
                assertThat(restoredAdmin.getPasswordLastChangedAt())
                                .as("password-change timestamp must survive restore")
                                .isEqualTo(originalPasswordChangedAt);
                assertThat(restoredAdmin.getCreatedAt())
                                .as("account creation time must survive restore")
                                .isEqualTo(originalCreatedAt);
        }

        /** Performs a full system restore as admin with fresh re-verification. */
        private void restoreSystemAsAdmin(String adminJwt, byte[] backupBytes) throws Exception {
                String token = obtainBackupToken(adminJwt, PASSWORD);
                MockMultipartFile file = new MockMultipartFile(
                                "file", "forkmyfolio-system-backup.json", "application/json", backupBytes);
                mockMvc.perform(multipart("/api/v1/admin/backup/restore/system").file(file)
                                .header("Authorization", "Bearer " + adminJwt)
                                .header("X-Backup-Token", token))
                                .andExpect(status().isNoContent());
        }

        private Skill findSkillByName(String name) {
                return skillRepository.findByName(name).orElse(null);
        }

        /**
         * Audit hill climb (§27): job applications (+notes), inbox messages,
         * guest passes and the analytics config now ride in user backups and
         * survive the round trip — previously a system restore wiped them
         * while no backup carried them.
         */
        @Test
        void restore_roundTrip_preservesExtendedDomains() throws Exception {
                String suffix = runSuffix();
                User owner = userRepository.findByEmail(email).orElseThrow();

                com.forkmyfolio.model.JobApplication app = new com.forkmyfolio.model.JobApplication();
                app.setOwner(owner);
                app.setJobTitle("Extended Probe Role " + suffix);
                app.setCompanyName("Probe Corp");
                app.setStatus(com.forkmyfolio.model.enums.ApplicationStatus.APPLIED);
                com.forkmyfolio.model.JobApplicationNote note = new com.forkmyfolio.model.JobApplicationNote();
                note.setContent("Interview booked");
                note.setJobApplication(app);
                app.getNotes().add(note);
                app = jobApplicationRepository.save(app);
                java.util.UUID appUuid = app.getUuid();
                java.util.UUID noteUuid = app.getNotes().get(0).getUuid();

                com.forkmyfolio.model.ContactMessage message = new com.forkmyfolio.model.ContactMessage();
                message.setUser(owner);
                message.setName("Probe Visitor");
                message.setEmail("visitor-" + suffix + "@example.com");
                message.setMessage("Hello from the extended-domains probe");
                message.setPriority(com.forkmyfolio.model.enums.MessagePriority.HIGH);
                message = contactMessageRepository.save(message);
                java.util.UUID messageUuid = message.getUuid();

                com.forkmyfolio.model.GuestPass pass = new com.forkmyfolio.model.GuestPass();
                pass.setOwner(owner);
                pass.setToken("probe-token-" + suffix);
                pass.setLabel("Recruiter pass");
                pass.setExpiresAt(Instant.now().plusSeconds(86400));
                pass = guestPassRepository.save(pass);
                java.util.UUID passUuid = pass.getUuid();

                com.forkmyfolio.model.UserAnalyticsConfig config = new com.forkmyfolio.model.UserAnalyticsConfig();
                config.setUser(owner);
                config.setMode(com.forkmyfolio.model.enums.AnalyticsOwnerMode.OWN);
                config.setProvider(com.forkmyfolio.model.enums.AnalyticsProviderType.UMAMI);
                config.setUmamiWebsiteId("probe-site-" + suffix);
                config.setUmamiApiKeyLast4("1234");
                config = userAnalyticsConfigRepository.save(config);
                java.util.UUID configUuid = config.getUuid();

                // Download backup: extended blocks must be present.
                String backupToken = obtainBackupToken();
                MvcResult download = mockMvc.perform(get("/api/v1/me/backup")
                                .header("Authorization", "Bearer " + jwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isOk())
                                .andReturn();
                byte[] backupJson = download.getResponse().getContentAsByteArray();
                JsonNode data = objectMapper.readTree(backupJson).path("data");
                assertThat(data.path("jobApplications").isArray()).isTrue();
                assertThat(data.path("jobApplications").get(0).path("uuid").asText()).isEqualTo(appUuid.toString());
                assertThat(data.path("jobApplications").get(0).path("notes").get(0).path("uuid").asText())
                                .isEqualTo(noteUuid.toString());
                assertThat(data.path("contactMessages").get(0).path("uuid").asText()).isEqualTo(messageUuid.toString());
                assertThat(data.path("guestPasses").get(0).path("uuid").asText()).isEqualTo(passUuid.toString());
                assertThat(data.path("userAnalyticsConfig").path("uuid").asText()).isEqualTo(configUuid.toString());

                // Destroy the live extended rows, then restore.
                // (findAll + deleteAll: derived delete queries need an ambient
                // transaction, which this deliberately non-transactional test
                // does not have — SimpleJpaRepository.deleteAll is transactional.)
                jobApplicationRepository.deleteAll(jobApplicationRepository.findByOwner(owner));
                contactMessageRepository.deleteAll(contactMessageRepository.findByUserOrderByCreatedAtDesc(owner));
                guestPassRepository.deleteAll(guestPassRepository.findByOwner(owner));
                userAnalyticsConfigRepository.findByUserId(owner.getId())
                                .ifPresent(userAnalyticsConfigRepository::delete);
                assertThat(jobApplicationRepository.findByOwner(owner)).isEmpty();

                MockMultipartFile file = new MockMultipartFile(
                                "file", "forkmyfolio-backup.json", "application/json", backupJson);
                mockMvc.perform(multipart("/api/v1/me/backup/restore").file(file)
                                .header("Authorization", "Bearer " + jwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isNoContent());

                // Everything is back, identities preserved.
                var restoredApps = jobApplicationRepository.findByOwner(owner);
                assertThat(restoredApps).hasSize(1);
                assertThat(restoredApps.get(0).getUuid()).isEqualTo(appUuid);
                var restoredNotes = jobApplicationNoteRepository
                                .findByJobApplicationOrderByCreatedAtDesc(restoredApps.get(0));
                assertThat(restoredNotes).hasSize(1);
                assertThat(restoredNotes.get(0).getUuid()).isEqualTo(noteUuid);
                assertThat(contactMessageRepository.findByUserOrderByCreatedAtDesc(owner)).hasSize(1);
                assertThat(contactMessageRepository.findByUserOrderByCreatedAtDesc(owner).get(0).getUuid())
                                .isEqualTo(messageUuid);
                assertThat(guestPassRepository.findByOwner(owner)).hasSize(1);
                assertThat(guestPassRepository.findByOwner(owner).get(0).getUuid()).isEqualTo(passUuid);
                assertThat(guestPassRepository.findByOwner(owner).get(0).getToken()).isEqualTo("probe-token-" + suffix);
                var restoredConfig = userAnalyticsConfigRepository.findByUserId(owner.getId());
                assertThat(restoredConfig).isPresent();
                assertThat(restoredConfig.get().getUuid()).isEqualTo(configUuid);
                assertThat(restoredConfig.get().getUmamiWebsiteId()).isEqualTo("probe-site-" + suffix);

                // Shared-container hygiene: remove the extended rows we seeded so
                // later classes' user-deletion cleanups don't hit FK violations
                // on job_applications (§27 follow-up to the first full-suite run).
                jobApplicationRepository.deleteAll(jobApplicationRepository.findByOwner(owner));
                contactMessageRepository.deleteAll(contactMessageRepository.findByUserOrderByCreatedAtDesc(owner));
                guestPassRepository.deleteAll(guestPassRepository.findByOwner(owner));
                userAnalyticsConfigRepository.findByUserId(owner.getId())
                                .ifPresent(userAnalyticsConfigRepository::delete);
        }

        /**
         * Audit hill climb (§27): announcements and visitor counters ride in
         * SYSTEM backups (previously wiped and lost). Legacy files without
         * the blocks still restore (covered by the catalogue test above).
         */
        @Test
        void systemBackup_roundTrip_preservesAnnouncementsAndVisitorStats() throws Exception {
                String suffix = runSuffix();
                String adminEmail = "backup-globals-admin-" + suffix + "@example.com";
                seedUser(adminEmail, "backup-globals-admin-" + suffix, true, Role.ADMIN);
                User admin = userRepository.findByEmail(adminEmail).orElseThrow();
                String adminJwt = realLogin(adminEmail, PASSWORD);

                com.forkmyfolio.model.Announcement announcement = new com.forkmyfolio.model.Announcement();
                announcement.setTitle("Globals Probe " + suffix);
                announcement.setMessage("Announcement fidelity probe");
                announcement.setSender(admin);
                announcement = announcementRepository.save(announcement);
                java.util.UUID announcementUuid = announcement.getUuid();

                com.forkmyfolio.model.VisitorStats stats = new com.forkmyfolio.model.VisitorStats();
                stats.setType(com.forkmyfolio.model.enums.VisitorStatType.PORTFOLIO_VIEW);
                stats.setRefId("globals-probe-" + suffix);
                stats.setCount(4242L);
                visitorStatsRepository.save(stats);

                String backupToken = obtainBackupToken(adminJwt, PASSWORD);
                MvcResult download = mockMvc.perform(get("/api/v1/admin/backup")
                                .header("Authorization", "Bearer " + adminJwt)
                                .header("X-Backup-Token", backupToken))
                                .andExpect(status().isOk())
                                .andReturn();
                byte[] fullBackupBytes = download.getResponse().getContentAsByteArray();
                JsonNode backupFile = objectMapper.readTree(fullBackupBytes);
                assertThat(backupFile.path("announcements").isArray()).isTrue();
                assertThat(backupFile.path("visitorStats").isArray()).isTrue();
                boolean announcementFound = false;
                for (var node : backupFile.path("announcements")) {
                        if (announcementUuid.toString().equals(node.path("uuid").asText())) {
                                announcementFound = true;
                                assertThat(node.path("senderEmail").asText()).isEqualTo(adminEmail);
                        }
                }
                assertThat(announcementFound).as("the announcement must ride in the system backup").isTrue();

                // Self-healing full restore, then verify globals are back.
                String adminJwt2 = realLogin(adminEmail, PASSWORD);
                restoreSystemAsAdmin(adminJwt2, fullBackupBytes);

                var restoredAnnouncement = announcementRepository.findByUuid(announcementUuid);
                assertThat(restoredAnnouncement).as("the announcement must survive system restore").isPresent();
                assertThat(restoredAnnouncement.get().getTitle()).isEqualTo("Globals Probe " + suffix);
                assertThat(restoredAnnouncement.get().getSender()).isNotNull();
                // Sender is a lazy proxy outside a session: compare by id only.
                assertThat(restoredAnnouncement.get().getSender().getId())
                                .isEqualTo(userRepository.findByEmail(adminEmail).orElseThrow().getId());

                var restoredStats = visitorStatsRepository.findByTypeAndRefId(
                                com.forkmyfolio.model.enums.VisitorStatType.PORTFOLIO_VIEW,
                                "globals-probe-" + suffix);
                assertThat(restoredStats).as("visitor counters must survive system restore").isPresent();
                assertThat(restoredStats.get().getCount()).isEqualTo(4242L);

                // Shared-container hygiene (see extended-domains test above).
                announcementRepository.delete(restoredAnnouncement.get());
                visitorStatsRepository.delete(restoredStats.get());
        }
}
