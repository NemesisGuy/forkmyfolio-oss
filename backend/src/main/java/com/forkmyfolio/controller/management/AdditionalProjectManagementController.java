package com.forkmyfolio.controller.management;

import com.forkmyfolio.advice.ApiResponseWrapper;
import com.forkmyfolio.dto.create.CreateAdditionalProjectRequest;
import com.forkmyfolio.dto.response.AdditionalProjectDto;
import com.forkmyfolio.dto.update.UpdateAdditionalProjectRequest;
import com.forkmyfolio.mapper.AdditionalProjectMapper;
import com.forkmyfolio.model.AdditionalProject;
import com.forkmyfolio.model.User;
import com.forkmyfolio.service.AdditionalProjectService;
import com.forkmyfolio.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * K2 (KNOWN_ISSUES §26b): owner CRUD for lightweight additional projects.
 */
@RestController
@RequestMapping("/api/v1/me/additional-projects")
@Tag(name = "Additional Project Management (Me)", description = "Endpoints for the authenticated user to manage their own additional projects.")
@RequiredArgsConstructor
@PreAuthorize("hasRole('USER')")
@SecurityRequirement(name = "bearerAuth")
public class AdditionalProjectManagementController {

    private final AdditionalProjectService additionalProjectService;
    private final UserService userService;
    private final AdditionalProjectMapper additionalProjectMapper;

    @GetMapping
    @Operation(summary = "Get all of my additional projects")
    public ResponseEntity<ApiResponseWrapper<List<AdditionalProjectDto>>> getMyAdditionalProjects() {
        User currentUser = userService.getCurrentAuthenticatedUser();
        List<AdditionalProject> projects = additionalProjectService.getAdditionalProjectsForUser(currentUser);
        return ResponseEntity.ok(new ApiResponseWrapper<>(additionalProjectMapper.toDtoList(projects)));
    }

    @GetMapping("/{uuid}")
    @Operation(summary = "Get one of my additional projects by its UUID")
    public ResponseEntity<ApiResponseWrapper<AdditionalProjectDto>> getMyAdditionalProjectByUuid(@PathVariable UUID uuid) {
        User currentUser = userService.getCurrentAuthenticatedUser();
        AdditionalProject project = additionalProjectService.findAdditionalProjectByUuidAndUser(uuid, currentUser);
        return ResponseEntity.ok(new ApiResponseWrapper<>(additionalProjectMapper.toDto(project)));
    }

    @PostMapping
    @Operation(summary = "Create a new additional project for myself")
    public ResponseEntity<ApiResponseWrapper<AdditionalProjectDto>> createMyAdditionalProject(
            @Valid @RequestBody CreateAdditionalProjectRequest createRequest) {
        User currentUser = userService.getCurrentAuthenticatedUser();
        AdditionalProject newProjectDetails = additionalProjectMapper.toEntity(createRequest);
        AdditionalProject createdProject = additionalProjectService.createAdditionalProject(newProjectDetails, currentUser);
        return new ResponseEntity<>(new ApiResponseWrapper<>(additionalProjectMapper.toDto(createdProject)),
                HttpStatus.CREATED);
    }

    @PutMapping("/{uuid}")
    @Operation(summary = "Update one of my additional projects")
    public ResponseEntity<ApiResponseWrapper<AdditionalProjectDto>> updateMyAdditionalProject(
            @PathVariable UUID uuid, @Valid @RequestBody UpdateAdditionalProjectRequest updateRequest) {
        User currentUser = userService.getCurrentAuthenticatedUser();
        AdditionalProject updatedProjectData = additionalProjectMapper.toEntity(updateRequest);
        AdditionalProject updatedProject = additionalProjectService.updateAdditionalProject(uuid, updatedProjectData, currentUser);
        return ResponseEntity.ok(new ApiResponseWrapper<>(additionalProjectMapper.toDto(updatedProject)));
    }

    @DeleteMapping("/{uuid}")
    @Operation(summary = "Delete one of my additional projects")
    public ResponseEntity<Void> deleteMyAdditionalProject(@PathVariable UUID uuid) {
        User currentUser = userService.getCurrentAuthenticatedUser();
        additionalProjectService.deleteAdditionalProject(uuid, currentUser);
        return ResponseEntity.noContent().build();
    }
}
