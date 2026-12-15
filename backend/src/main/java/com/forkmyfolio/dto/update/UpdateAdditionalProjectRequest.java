package com.forkmyfolio.dto.update;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

@Data
@Schema(name = "UpdateAdditionalProjectRequest", description = "Request body for updating an existing additional project.")
public class UpdateAdditionalProjectRequest {

    @NotBlank(message = "Additional project name cannot be blank")
    @Size(max = 255, message = "Additional project name must be at most 255 characters")
    @Schema(description = "The name of the additional project.", example = "Homelab monitoring dashboard", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @Size(max = 500, message = "Summary must be at most 500 characters")
    @Schema(description = "One-line summary of the additional project.")
    private String summary;

    @Size(max = 255, message = "Tech stack must be at most 255 characters")
    @Schema(description = "Free-form tech stack label.")
    private String techStack;

    @URL(message = "Live URL must be a valid URL")
    @Size(max = 512, message = "Live URL must be at most 512 characters")
    @Schema(description = "URL to the live deployment, if any.")
    private String liveUrl;

    @URL(message = "Repository URL must be a valid URL")
    @Size(max = 512, message = "Repository URL must be at most 512 characters")
    @Schema(description = "URL to the project's code repository, if any.")
    private String repoUrl;

    @Size(max = 512, message = "Blog post URL must be at most 512 characters")
    @Schema(description = "URL to a blog post / article / write-up about the project, if any.")
    private String blogPostUrl;

    // §27f attribute groups (all optional).
    private com.forkmyfolio.model.enums.ProjectStatus status;
    private java.time.LocalDate startedAt;
    private java.time.LocalDate endedAt;
    private com.forkmyfolio.model.enums.LicenseType licenseType;

    @Size(max = 512, message = "License URL must be at most 512 characters")
    private String licenseUrl;

    private com.forkmyfolio.model.enums.OwnershipType ownershipType;

    @Size(max = 64, message = "Active users must be at most 64 characters")
    private String activeUsers;

    @jakarta.validation.constraints.Min(value = 0, message = "Test count cannot be negative")
    private Integer testCount;

    @jakarta.validation.constraints.Min(value = 0, message = "Coverage cannot be negative")
    @jakarta.validation.constraints.Max(value = 100, message = "Coverage cannot exceed 100")
    private Integer coveragePercent;

    @Size(max = 512, message = "Performance note must be at most 512 characters")
    private String performanceNote;

    @Size(max = 512, message = "Architecture note must be at most 512 characters")
    private String architectureNote;

    /** §27h: architectural styles (multi-valued; null/empty = unspecified). */
    private java.util.List<com.forkmyfolio.model.enums.ArchitectureStyle> architectureStyles;


    @NotNull(message = "Visibility status cannot be null.")
    @Schema(description = "Whether the entry is visible on the public portfolio and in exports.", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean visible;

    @NotNull(message = "Display order cannot be null.")
    @Schema(description = "The order in which this entry should be displayed.", example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer displayOrder;
}
