package com.forkmyfolio.service.impl;

import com.forkmyfolio.exception.ResourceNotFoundException;
import com.forkmyfolio.model.JobApplication;
import com.forkmyfolio.model.JobApplicationNote;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.enums.ApplicationStatus;
import com.forkmyfolio.repository.JobApplicationNoteRepository;
import com.forkmyfolio.repository.JobApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobApplicationServiceImplTest {

    @Mock
    private JobApplicationRepository jobApplicationRepository;

    @Mock
    private JobApplicationNoteRepository jobApplicationNoteRepository;

    @InjectMocks
    private JobApplicationServiceImpl jobApplicationService;

    private User currentUser;
    private JobApplication mockApplication;
    private UUID appUuid;

    @BeforeEach
    void setUp() {
        currentUser = new User();
        currentUser.setId(1L);

        appUuid = UUID.randomUUID();
        mockApplication = JobApplication.builder()
                .id(1L)
                .uuid(appUuid)
                .jobTitle("Dev")
                .companyName("TestCo")
                .owner(currentUser)
                .status(ApplicationStatus.APPLIED)
                .notes(new ArrayList<>())
                .build();
    }

    @Test
    void getApplicationByUuid_ShouldReturnApplication_WhenOwnedByUser() {
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));

        JobApplication result = jobApplicationService.getApplicationByUuid(appUuid, currentUser);

        assertNotNull(result);
        assertEquals(appUuid, result.getUuid());
        verify(jobApplicationRepository).findByUuid(appUuid);
    }

    @Test
    void getApplicationByUuid_ShouldConcealForeignApplicationAsNotFound_WhenNotOwned() {
        // Phase 7.4 (403/404 policy): cross-tenant access is concealed as 404
        // (ResourceNotFound) — identical to the uuid-miss case, so existence
        // of another user's application is never disclosed through probing.
        User otherUser = new User();
        otherUser.setId(2L);

        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));

        assertThrows(ResourceNotFoundException.class,
                () -> jobApplicationService.getApplicationByUuid(appUuid, otherUser));
    }

    @Test
    void createApplication_ShouldSaveAndReturnApplication() {
        JobApplication newApp = new JobApplication();
        newApp.setJobTitle("New Job");

        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication saved = jobApplicationService.createApplication(newApp, "Initial Note", currentUser);

        assertNotNull(saved);
        assertEquals(currentUser, saved.getOwner());
        assertEquals(ApplicationStatus.DRAFT, saved.getStatus());
        assertNotNull(saved.getStatusUpdatedAt());
        assertFalse(saved.getNotes().isEmpty());
        assertEquals("Initial Note", saved.getNotes().get(0).getContent());
    }

    // --- K5 (§26e): create/update status + appliedAt ---

    @Test
    void createApplication_appliedWithExplicitAppliedAt_persistsBoth() {
        JobApplication newApp = new JobApplication();
        newApp.setJobTitle("Applied Role");
        newApp.setStatus(ApplicationStatus.APPLIED);
        LocalDateTime appliedAt = LocalDateTime.of(2026, 11, 1, 9, 30);
        newApp.setAppliedAt(appliedAt);
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication saved = jobApplicationService.createApplication(newApp, null, currentUser);

        assertEquals(ApplicationStatus.APPLIED, saved.getStatus());
        assertEquals(appliedAt, saved.getAppliedAt());
    }

    @Test
    void createApplication_withoutStatus_defaultsToDraft() {
        JobApplication newApp = new JobApplication();
        newApp.setJobTitle("Draft Role");
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication saved = jobApplicationService.createApplication(newApp, null, currentUser);

        assertEquals(ApplicationStatus.DRAFT, saved.getStatus());
        assertNull(saved.getAppliedAt());
    }

    @Test
    void createApplication_appliedWithoutAppliedAt_getsNonNullAppliedAt() {
        JobApplication newApp = new JobApplication();
        newApp.setJobTitle("Applied No Date");
        newApp.setStatus(ApplicationStatus.APPLIED);
        newApp.setDiscoveredAt(LocalDate.of(2026, 10, 15));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication saved = jobApplicationService.createApplication(newApp, null, currentUser);

        assertEquals(LocalDate.of(2026, 10, 15).atStartOfDay(), saved.getAppliedAt());
    }

    @Test
    void createApplication_appliedWithoutDiscoveredAt_stampsNow() {
        JobApplication newApp = new JobApplication();
        newApp.setJobTitle("Applied Now");
        newApp.setStatus(ApplicationStatus.APPLIED);
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        LocalDateTime before = LocalDateTime.now();
        JobApplication saved = jobApplicationService.createApplication(newApp, null, currentUser);

        assertNotNull(saved.getAppliedAt());
        assertFalse(saved.getAppliedAt().isBefore(before));
    }

    @Test
    void updateApplication_statusChangeToApplied_stampsAppliedAtWhenAbsent() {
        mockApplication.setStatus(ApplicationStatus.DRAFT);
        mockApplication.setAppliedAt(null);
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication updates = new JobApplication();
        updates.setStatus(ApplicationStatus.APPLIED);

        JobApplication result = jobApplicationService.updateApplication(appUuid, updates, null, currentUser);

        assertEquals(ApplicationStatus.APPLIED, result.getStatus());
        assertNotNull(result.getAppliedAt());
        assertEquals(result.getStatusUpdatedAt(), result.getAppliedAt());
    }

    @Test
    void updateApplication_statusChangeWithDiscoveredDate_defaultsAppliedAtToDiscoveredDay() {
        // §27c (owner prod screenshot): INTERESTED (discovered 2026-12-10, no
        // appliedAt) -> REJECTED stamped appliedAt=today+time. The update
        // default must mirror CREATE: discovered date at start-of-day.
        mockApplication.setStatus(ApplicationStatus.INTERESTED);
        mockApplication.setAppliedAt(null);
        mockApplication.setDiscoveredAt(LocalDate.of(2026, 12, 10));
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication updates = new JobApplication();
        updates.setStatus(ApplicationStatus.REJECTED);

        JobApplication result = jobApplicationService.updateApplication(appUuid, updates, null, currentUser);

        assertEquals(ApplicationStatus.REJECTED, result.getStatus());
        assertEquals(LocalDateTime.of(2026, 12, 10, 0, 0), result.getAppliedAt());
    }

    @Test
    void updateApplication_explicitAppliedAt_appliesIt() {
        mockApplication.setStatus(ApplicationStatus.DRAFT);
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication updates = new JobApplication();
        updates.setStatus(ApplicationStatus.APPLIED);
        LocalDateTime explicit = LocalDateTime.of(2026, 9, 3, 14, 0);
        updates.setAppliedAt(explicit);

        JobApplication result = jobApplicationService.updateApplication(appUuid, updates, null, currentUser);

        assertEquals(explicit, result.getAppliedAt());
    }

    @Test
    void updateApplication_ShouldUpdateFieldsAndStatus() {
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication updates = new JobApplication();
        updates.setJobTitle("Updated Title");
        updates.setStatus(ApplicationStatus.INTERVIEWING);

        JobApplication result = jobApplicationService.updateApplication(appUuid, updates, null, currentUser);

        assertEquals("Updated Title", result.getJobTitle());
        assertEquals(ApplicationStatus.INTERVIEWING, result.getStatus());
        verify(jobApplicationRepository).save(mockApplication);
    }

    /**
     * Phase 8.4 visibility-preservation regression: a PUT that omits
     * {@code visible} (null) must NOT change the stored visibility — the
     * previous implementation unconditionally applied the transient entity's
     * primitive default (false) and silently hid the application.
     */
    @Test
    void updateApplication_omittedVisible_preservesStoredVisibility() {
        mockApplication.setVisible(true);
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication updates = new JobApplication();
        updates.setJobTitle("Updated Title");

        JobApplication result = jobApplicationService.updateApplication(appUuid, updates, null, currentUser);

        assertEquals("Updated Title", result.getJobTitle());
        assertTrue(result.isVisible(), "omitted visible must preserve the stored true value");
    }

    @Test
    void updateApplication_explicitVisible_false_appliesFalse() {
        mockApplication.setVisible(true);
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication updates = new JobApplication();

        JobApplication result = jobApplicationService.updateApplication(appUuid, updates, Boolean.FALSE, currentUser);

        assertFalse(result.isVisible(), "explicit false must be applied");
    }

    @Test
    void updateApplication_explicitVisible_true_appliesTrue() {
        mockApplication.setVisible(false);
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplication updates = new JobApplication();

        JobApplication result = jobApplicationService.updateApplication(appUuid, updates, Boolean.TRUE, currentUser);

        assertTrue(result.isVisible(), "explicit true must be applied");
    }

    @Test
    void addNote_ShouldCreateAndLinkNote() {
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationNoteRepository.save(any(JobApplicationNote.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplicationNote note = jobApplicationService.addNote(appUuid, "Test Note", currentUser);

        assertNotNull(note);
        assertEquals("Test Note", note.getContent());
        assertEquals(mockApplication, note.getJobApplication());
        assertTrue(mockApplication.getNotes().contains(note));
        // Legacy overload defaults to GENERAL (§27d).
        assertEquals(com.forkmyfolio.model.enums.NoteCategory.GENERAL, note.getCategory());
    }

    @Test
    void addNote_withCategory_persistsCategory() {
        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationNoteRepository.save(any(JobApplicationNote.class))).thenAnswer(i -> i.getArguments()[0]);

        JobApplicationNote note = jobApplicationService.addNote(appUuid, "Went with an internal candidate",
                com.forkmyfolio.model.enums.NoteCategory.REJECTION, currentUser);

        assertEquals(com.forkmyfolio.model.enums.NoteCategory.REJECTION, note.getCategory());
    }

    @Test
    void deleteNote_ShouldRemoveNote_WhenOwned() {
        UUID noteUuid = UUID.randomUUID();
        JobApplicationNote note = new JobApplicationNote();
        note.setUuid(noteUuid);
        note.setJobApplication(mockApplication);

        when(jobApplicationRepository.findByUuid(appUuid)).thenReturn(Optional.of(mockApplication));
        when(jobApplicationNoteRepository.findByUuid(noteUuid)).thenReturn(Optional.of(note));

        jobApplicationService.deleteNote(appUuid, noteUuid, currentUser);

        verify(jobApplicationNoteRepository).delete(note);
    }
}
