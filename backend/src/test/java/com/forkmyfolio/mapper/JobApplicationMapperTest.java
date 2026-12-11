package com.forkmyfolio.mapper;

import com.forkmyfolio.dto.create.CreateJobApplicationRequest;
import com.forkmyfolio.dto.update.UpdateJobApplicationRequest;
import com.forkmyfolio.model.JobApplication;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.enums.ApplicationStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class JobApplicationMapperTest {

    private final JobApplicationMapper mapper = new JobApplicationMapper();

    @Test
    void createRequestCopiesStatusAndAppliedAtWhenPresent() {
        CreateJobApplicationRequest request = new CreateJobApplicationRequest();
        request.setJobTitle("Dev");
        request.setCompanyName("Acme");
        request.setStatus(ApplicationStatus.APPLIED);
        LocalDateTime appliedAt = LocalDateTime.of(2026, 11, 2, 10, 0);
        request.setAppliedAt(appliedAt);

        JobApplication entity = mapper.toEntity(request, new User());

        assertThat(entity.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(entity.getAppliedAt()).isEqualTo(appliedAt);
    }

    @Test
    void updateRequestCopiesAppliedAt() {
        UpdateJobApplicationRequest request = new UpdateJobApplicationRequest();
        request.setStatus(ApplicationStatus.INTERVIEW_SCHEDULED);
        LocalDateTime appliedAt = LocalDateTime.of(2026, 10, 20, 8, 15);
        request.setAppliedAt(appliedAt);

        JobApplication entity = mapper.toEntity(request);

        assertThat(entity.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW_SCHEDULED);
        assertThat(entity.getAppliedAt()).isEqualTo(appliedAt);
    }
}
