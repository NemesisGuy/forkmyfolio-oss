package com.forkmyfolio.service.impl;

import com.forkmyfolio.exception.ResourceNotFoundException;
import com.forkmyfolio.model.AdditionalProject;
import com.forkmyfolio.model.User;
import com.forkmyfolio.repository.AdditionalProjectRepository;
import com.forkmyfolio.service.AdditionalProjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * K2 (KNOWN_ISSUES §26b): owner-scoped CRUD for additional projects.
 * Ownership follows the ProjectServiceImpl 404-conceal pattern — a foreign
 * UUID is indistinguishable from a nonexistent one.
 */
@Service
@RequiredArgsConstructor
public class AdditionalProjectServiceImpl implements AdditionalProjectService {

    private final AdditionalProjectRepository additionalProjectRepository;

    @Override
    @Transactional(readOnly = true)
    public List<AdditionalProject> getAdditionalProjectsForUser(User user) {
        return additionalProjectRepository.findByUserOrderByDisplayOrderAsc(user);
    }

    @Override
    @Transactional(readOnly = true)
    public AdditionalProject findAdditionalProjectByUuidAndUser(UUID uuid, User user) {
        AdditionalProject project = additionalProjectRepository.findByUuid(uuid)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Additional project with UUID " + uuid + " not found."));
        if (!project.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException(
                    "Additional project with UUID " + uuid + " not found.");
        }
        return project;
    }

    @Override
    @Transactional
    @CacheEvict(value = "publicPortfolios", key = "#owner.slug")
    public AdditionalProject createAdditionalProject(AdditionalProject project, User owner) {
        validatePeriod(project.getStartedAt(), project.getEndedAt());
        project.setUser(owner);
        if (project.getDisplayOrder() == null) {
            project.setDisplayOrder(0);
        }
        return additionalProjectRepository.save(project);
    }

    @Override
    @Transactional
    @CacheEvict(value = "publicPortfolios", key = "#user.slug")
    public AdditionalProject updateAdditionalProject(UUID uuid, AdditionalProject projectWithUpdates, User user) {
        AdditionalProject existing = findAdditionalProjectByUuidAndUser(uuid, user);
        existing.setName(projectWithUpdates.getName());
        existing.setSummary(projectWithUpdates.getSummary());
        existing.setTechStack(projectWithUpdates.getTechStack());
        existing.setLiveUrl(projectWithUpdates.getLiveUrl());
        existing.setRepoUrl(projectWithUpdates.getRepoUrl());
        existing.setBlogPostUrl(projectWithUpdates.getBlogPostUrl());
        validatePeriod(projectWithUpdates.getStartedAt(), projectWithUpdates.getEndedAt());
        existing.setStatus(projectWithUpdates.getStatus());
        existing.setStartedAt(projectWithUpdates.getStartedAt());
        existing.setEndedAt(projectWithUpdates.getEndedAt());
        existing.setLicenseType(projectWithUpdates.getLicenseType());
        existing.setLicenseUrl(projectWithUpdates.getLicenseUrl());
        existing.setOwnershipType(projectWithUpdates.getOwnershipType());
        existing.setActiveUsers(projectWithUpdates.getActiveUsers());
        existing.setTestCount(projectWithUpdates.getTestCount());
        existing.setCoveragePercent(projectWithUpdates.getCoveragePercent());
        existing.setPerformanceNote(projectWithUpdates.getPerformanceNote());
        existing.setArchitectureNote(projectWithUpdates.getArchitectureNote());
        existing.setArchitectureStyles(projectWithUpdates.getArchitectureStyles());
        existing.setVisible(projectWithUpdates.isVisible());
        if (projectWithUpdates.getDisplayOrder() != null) {
            existing.setDisplayOrder(projectWithUpdates.getDisplayOrder());
        }
        return additionalProjectRepository.save(existing);
    }

    /** §27f: an ended-before-started period is a client error, not data. */
    private void validatePeriod(java.time.LocalDate startedAt, java.time.LocalDate endedAt) {
        if (startedAt != null && endedAt != null && endedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("Project end date cannot be before its start date.");
        }
    }

    @Override
    @Transactional
    @CacheEvict(value = "publicPortfolios", key = "#user.slug")
    public void deleteAdditionalProject(UUID uuid, User user) {
        AdditionalProject project = findAdditionalProjectByUuidAndUser(uuid, user);
        additionalProjectRepository.delete(project);
    }
}
