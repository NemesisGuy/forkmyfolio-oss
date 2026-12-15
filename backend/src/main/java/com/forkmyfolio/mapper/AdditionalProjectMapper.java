package com.forkmyfolio.mapper;

import com.forkmyfolio.dto.create.CreateAdditionalProjectRequest;
import com.forkmyfolio.dto.response.AdditionalProjectDto;
import com.forkmyfolio.dto.update.UpdateAdditionalProjectRequest;
import com.forkmyfolio.model.AdditionalProject;
import com.forkmyfolio.model.User;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Mapper between {@link AdditionalProject} entities and their DTOs
 * (K2, KNOWN_ISSUES §26b). The owner is never set from a request DTO —
 * the service assigns it from the authenticated principal.
 */
@Component
public class AdditionalProjectMapper {

    public AdditionalProjectDto toDto(AdditionalProject project) {
        if (project == null) {
            return null;
        }
        AdditionalProjectDto dto = new AdditionalProjectDto();
        dto.setUuid(project.getUuid());
        dto.setName(project.getName());
        dto.setSummary(project.getSummary());
        dto.setTechStack(project.getTechStack());
        dto.setLiveUrl(project.getLiveUrl());
        dto.setRepoUrl(project.getRepoUrl());
        dto.setBlogPostUrl(project.getBlogPostUrl());
        dto.setStatus(project.getStatus());
        dto.setStartedAt(project.getStartedAt());
        dto.setEndedAt(project.getEndedAt());
        dto.setLicenseType(project.getLicenseType());
        dto.setLicenseUrl(project.getLicenseUrl());
        dto.setOwnershipType(project.getOwnershipType());
        dto.setActiveUsers(project.getActiveUsers());
        dto.setTestCount(project.getTestCount());
        dto.setCoveragePercent(project.getCoveragePercent());
        dto.setPerformanceNote(project.getPerformanceNote());
        dto.setArchitectureNote(project.getArchitectureNote());
        dto.setArchitectureStyles(parseArchitectureStyles(project.getArchitectureStyles()));
        dto.setDisplayOrder(project.getDisplayOrder());
        dto.setVisible(project.isVisible());
        return dto;
    }

    public List<AdditionalProjectDto> toDtoList(List<AdditionalProject> projects) {
        if (projects == null) {
            return Collections.emptyList();
        }
        return projects.stream().filter(Objects::nonNull).map(this::toDto).collect(Collectors.toList());
    }

    public AdditionalProject toEntity(CreateAdditionalProjectRequest request) {
        if (request == null) {
            return null;
        }
        AdditionalProject project = new AdditionalProject();
        project.setName(request.getName());
        project.setSummary(request.getSummary());
        project.setTechStack(request.getTechStack());
        project.setLiveUrl(request.getLiveUrl());
        project.setRepoUrl(request.getRepoUrl());
        project.setBlogPostUrl(request.getBlogPostUrl());
        project.setStatus(request.getStatus());
        project.setStartedAt(request.getStartedAt());
        project.setEndedAt(request.getEndedAt());
        project.setLicenseType(request.getLicenseType());
        project.setLicenseUrl(request.getLicenseUrl());
        project.setOwnershipType(request.getOwnershipType());
        project.setActiveUsers(request.getActiveUsers());
        project.setTestCount(request.getTestCount());
        project.setCoveragePercent(request.getCoveragePercent());
        project.setPerformanceNote(request.getPerformanceNote());
        project.setArchitectureNote(request.getArchitectureNote());
        project.setArchitectureStyles(joinArchitectureStyles(request.getArchitectureStyles()));
        project.setVisible(request.isVisible());
        project.setDisplayOrder(request.getDisplayOrder() == null ? 0 : request.getDisplayOrder());
        return project;
    }

    public AdditionalProject toEntity(UpdateAdditionalProjectRequest request) {
        if (request == null) {
            return null;
        }
        AdditionalProject project = new AdditionalProject();
        project.setName(request.getName());
        project.setSummary(request.getSummary());
        project.setTechStack(request.getTechStack());
        project.setLiveUrl(request.getLiveUrl());
        project.setRepoUrl(request.getRepoUrl());
        project.setBlogPostUrl(request.getBlogPostUrl());
        project.setStatus(request.getStatus());
        project.setStartedAt(request.getStartedAt());
        project.setEndedAt(request.getEndedAt());
        project.setLicenseType(request.getLicenseType());
        project.setLicenseUrl(request.getLicenseUrl());
        project.setOwnershipType(request.getOwnershipType());
        project.setActiveUsers(request.getActiveUsers());
        project.setTestCount(request.getTestCount());
        project.setCoveragePercent(request.getCoveragePercent());
        project.setPerformanceNote(request.getPerformanceNote());
        project.setArchitectureNote(request.getArchitectureNote());
        project.setArchitectureStyles(joinArchitectureStyles(request.getArchitectureStyles()));
        project.setVisible(Boolean.TRUE.equals(request.getVisible()));
        project.setDisplayOrder(request.getDisplayOrder() == null ? 0 : request.getDisplayOrder());
        return project;
    }

    /**
     * Converts an {@link AdditionalProjectDto} (typically from a backup) to a
     * new entity, preserving the original UUID so identity survives restore.
     */
    public AdditionalProject toEntityFromDto(AdditionalProjectDto dto, User user) {
        if (dto == null) {
            return null;
        }
        AdditionalProject project = new AdditionalProject();
        project.setUuid(dto.getUuid());
        project.setUser(user);
        project.setName(dto.getName());
        project.setSummary(dto.getSummary());
        project.setTechStack(dto.getTechStack());
        project.setLiveUrl(dto.getLiveUrl());
        project.setRepoUrl(dto.getRepoUrl());
        project.setBlogPostUrl(dto.getBlogPostUrl());
        project.setStatus(dto.getStatus());
        project.setStartedAt(dto.getStartedAt());
        project.setEndedAt(dto.getEndedAt());
        project.setLicenseType(dto.getLicenseType());
        project.setLicenseUrl(dto.getLicenseUrl());
        project.setOwnershipType(dto.getOwnershipType());
        project.setActiveUsers(dto.getActiveUsers());
        project.setTestCount(dto.getTestCount());
        project.setCoveragePercent(dto.getCoveragePercent());
        project.setPerformanceNote(dto.getPerformanceNote());
        project.setArchitectureNote(dto.getArchitectureNote());
        project.setArchitectureStyles(joinArchitectureStyles(dto.getArchitectureStyles()));
        project.setDisplayOrder(dto.getDisplayOrder() == null ? 0 : dto.getDisplayOrder());
        project.setVisible(dto.isVisible());
        return project;
    }

    // §27h: architecture styles persist comma-joined; the API carries a list.
    static java.util.List<com.forkmyfolio.model.enums.ArchitectureStyle> parseArchitectureStyles(String csv) {
        if (csv == null || csv.isBlank()) {
            return java.util.List.of();
        }
        java.util.List<com.forkmyfolio.model.enums.ArchitectureStyle> out = new java.util.ArrayList<>();
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                out.add(com.forkmyfolio.model.enums.ArchitectureStyle.valueOf(trimmed));
            } catch (IllegalArgumentException ignored) {
                // Unknown legacy token — skip rather than fail the whole mapping.
            }
        }
        return out;
    }

    static String joinArchitectureStyles(java.util.List<com.forkmyfolio.model.enums.ArchitectureStyle> styles) {
        if (styles == null || styles.isEmpty()) {
            return null;
        }
        return styles.stream().filter(java.util.Objects::nonNull).map(Enum::name)
                .collect(java.util.stream.Collectors.joining(","));
    }
}
