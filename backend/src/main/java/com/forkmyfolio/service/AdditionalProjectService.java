package com.forkmyfolio.service;

import com.forkmyfolio.model.AdditionalProject;
import com.forkmyfolio.model.User;

import java.util.List;
import java.util.UUID;

/**
 * Service for a user's lightweight additional projects (K2, KNOWN_ISSUES
 * §26b). Domain-only (NAG-01 Rule 2): no DTOs cross this boundary.
 */
public interface AdditionalProjectService {

    List<AdditionalProject> getAdditionalProjectsForUser(User user);

    /**
     * Finds one entry by UUID, verifying ownership. Foreign and missing
     * UUIDs are concealed identically as not-found (404 policy).
     */
    AdditionalProject findAdditionalProjectByUuidAndUser(UUID uuid, User user);

    AdditionalProject createAdditionalProject(AdditionalProject project, User owner);

    AdditionalProject updateAdditionalProject(UUID uuid, AdditionalProject projectWithUpdates, User user);

    void deleteAdditionalProject(UUID uuid, User user);
}
