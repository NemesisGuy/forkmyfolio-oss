package com.forkmyfolio.service.impl;

import com.forkmyfolio.model.*;
import com.forkmyfolio.model.enums.SkillLevel;
import com.forkmyfolio.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BackupServiceImplTest {

    @Mock
    private UserService userService;

    @Mock
    private com.forkmyfolio.repository.UserRepository userRepository;

    @Mock
    private com.forkmyfolio.repository.SkillRepository skillRepository;

    @Mock
    private com.forkmyfolio.service.PresentationConfigService presentationConfigService;

    // Audit hill climb (§27): extended-domain repositories
    @Mock
    private com.forkmyfolio.repository.JobApplicationRepository jobApplicationRepository;

    @Mock
    private com.forkmyfolio.repository.ContactMessageRepository contactMessageRepository;

    @Mock
    private com.forkmyfolio.repository.GuestPassRepository guestPassRepository;

    @Mock
    private com.forkmyfolio.repository.UserAnalyticsConfigRepository userAnalyticsConfigRepository;

    @Mock
    private com.forkmyfolio.repository.AnnouncementRepository announcementRepository;

    @Mock
    private com.forkmyfolio.repository.VisitorStatsRepository visitorStatsRepository;

    @InjectMocks
    private BackupServiceImpl backupService;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(7L);
        testUser.setPortfolioProfile(new PortfolioProfile());
        testUser.setProjects(Set.of(new Project()));

        // Correctly set up Skill and UserSkill
        Skill skill = new Skill();
        skill.setName("Java");

        UserSkill userSkill = new UserSkill();
        userSkill.setUser(testUser);
        userSkill.setSkill(skill);
        userSkill.setLevel(SkillLevel.EXPERT);
        userSkill.setVisible(true);
        testUser.setUserSkills(Set.of(userSkill));

        testUser.setExperiences(Set.of(new Experience()));
        testUser.setTestimonials(Set.of(new Testimonial()));
        testUser.setQualifications(Set.of(new Qualification()));

        // Phase 10 (Workstream 4): seed a per-user setting override
        UserSetting setting = new UserSetting();
        setting.setName("portfolio.projects.show");
        setting.setValue("false");
        testUser.setUserSettings(Set.of(setting));
    }

    @Test
    void createBackupForUser_withFullData_shouldPopulateAllFields() {
        // Audit hill climb (§27): extended domains load via repositories.
        JobApplication jobApp = new JobApplication();
        jobApp.setJobTitle("Backend Engineer");
        when(jobApplicationRepository.findByOwner(testUser)).thenReturn(java.util.List.of(jobApp));
        ContactMessage message = new ContactMessage();
        message.setEmail("visitor@example.com");
        when(contactMessageRepository.findByUserOrderByCreatedAtDesc(testUser))
                .thenReturn(java.util.List.of(message));
        GuestPass pass = new GuestPass();
        pass.setLabel("Recruiter");
        when(guestPassRepository.findByOwner(testUser)).thenReturn(java.util.List.of(pass));
        UserAnalyticsConfig config = new UserAnalyticsConfig();
        when(userAnalyticsConfigRepository.findByUserId(7L)).thenReturn(java.util.Optional.of(config));

        // Act
        PortfolioBackup backup = backupService.createBackupForUser(testUser);

        // Assert
        assertNotNull(backup);
        assertNotNull(backup.getProfile());
        assertEquals(1, backup.getProjects().size());
        assertEquals(1, backup.getSkills().size());
        assertEquals(1, backup.getExperiences().size());
        assertEquals(1, backup.getTestimonials().size());
        assertEquals(1, backup.getQualifications().size());
        // Phase 10 (Workstream 4): per-user setting overrides ride in the backup
        assertNotNull(backup.getSettings());
        assertEquals(1, backup.getSettings().size());
        assertEquals("portfolio.projects.show", backup.getSettings().get(0).getName());
        assertEquals("false", backup.getSettings().get(0).getValue());
        // Audit hill climb (§27): extended domains populated from repositories
        assertEquals(1, backup.getJobApplications().size());
        assertEquals(1, backup.getContactMessages().size());
        assertEquals(1, backup.getGuestPasses().size());
        assertNotNull(backup.getUserAnalyticsConfig());
    }

    @Test
    void createBackupForUser_withEmptyData_shouldReturnEmptyContainer() {
        // Arrange
        User emptyUser = new User();
        emptyUser.setPortfolioProfile(null);
        emptyUser.setProjects(Collections.emptySet());
        emptyUser.setUserSkills(Collections.emptySet());
        emptyUser.setExperiences(Collections.emptySet());
        emptyUser.setTestimonials(Collections.emptySet());
        emptyUser.setQualifications(Collections.emptySet());

        // Act
        PortfolioBackup backup = backupService.createBackupForUser(emptyUser);

        // Assert
        assertNotNull(backup);
        assertNull(backup.getProfile());
        assertTrue(backup.getProjects().isEmpty());
        assertTrue(backup.getSkills().isEmpty());
        assertTrue(backup.getExperiences().isEmpty());
        assertTrue(backup.getTestimonials().isEmpty());
        assertTrue(backup.getQualifications().isEmpty());
        // Phase 10 (Workstream 4): null settings collection exports as empty
        assertNotNull(backup.getSettings());
        assertTrue(backup.getSettings().isEmpty());
    }

    @Test
    void createFullSystemBackup_shouldReturnList() {
        // Arrange
        when(userService.getAllUsersWithPortfolioData()).thenReturn(Collections.singletonList(testUser));

        // Act
        java.util.List<UserFullBackup> result = backupService.createFullSystemBackup();

        // Assert
        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals(testUser, result.get(0).getUser());
        assertNotNull(result.get(0).getPortfolio());
        verify(userService).getAllUsersWithPortfolioData();
    }

    @Test
    void getSkillCatalog_shouldReturnTheWholeCatalogue() {
        // KNOWN_ISSUES §10: the catalogue export must NOT filter by user
        // usage — skills no user has assigned must ride in the backup too,
        // otherwise a restore into an empty database rebuilds only a
        // partial catalogue.
        Skill referenced = new Skill();
        referenced.setName("Java");
        Skill unreferenced = new Skill();
        unreferenced.setName("Unreferenced Catalogue Probe");
        when(skillRepository.findAll()).thenReturn(java.util.List.of(referenced, unreferenced));

        java.util.List<Skill> result = backupService.getSkillCatalog();

        assertNotNull(result);
        assertEquals(2, result.size());
        verify(skillRepository).findAll();
    }
}
