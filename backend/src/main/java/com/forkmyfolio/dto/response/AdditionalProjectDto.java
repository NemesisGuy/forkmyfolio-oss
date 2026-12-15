package com.forkmyfolio.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "AdditionalProjectDto", description = "Represents a lightweight additional project in an API response.")
public class AdditionalProjectDto {

    @Schema(description = "The unique identifier for the additional project.")
    private UUID uuid;

    @Schema(description = "The name of the additional project.")
    private String name;

    @Schema(description = "One-line summary of the additional project.")
    private String summary;

    @Schema(description = "Free-form tech stack label.")
    private String techStack;

    @Schema(description = "URL to the live deployment, if any.")
    private String liveUrl;

    @Schema(description = "URL to the project's code repository, if any.")
    private String repoUrl;

    @Schema(description = "URL to a blog post / article / write-up about the project, if any.")
    private String blogPostUrl;

    // §27f attribute groups (all optional; null = unspecified).
    private com.forkmyfolio.model.enums.ProjectStatus status;
    private java.time.LocalDate startedAt;
    private java.time.LocalDate endedAt;
    private com.forkmyfolio.model.enums.LicenseType licenseType;
    private String licenseUrl;
    private com.forkmyfolio.model.enums.OwnershipType ownershipType;
    private String activeUsers;
    private Integer testCount;
    private Integer coveragePercent;
    private String performanceNote;
    private String architectureNote;

    /** §27h: architectural styles (multi-valued; null/empty = unspecified). */
    private java.util.List<com.forkmyfolio.model.enums.ArchitectureStyle> architectureStyles;


    @Schema(description = "The order in which to display this entry.")
    private Integer displayOrder;

    @Schema(description = "Whether the entry is visible on the public portfolio and in exports.")
    private boolean visible;
}
