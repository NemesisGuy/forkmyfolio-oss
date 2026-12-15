package com.forkmyfolio.dto.create;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

@Data
@Schema(name = "CreateAdditionalProjectRequest", description = "Data required to create a new additional project.")
public class CreateAdditionalProjectRequest {

    @NotBlank(message = "Additional project name cannot be blank")
    @Size(max = 255, message = "Additional project name must be at most 255 characters")
    @Schema(description = "The name of the additional project.", example = "Homelab monitoring dashboard")
    private String name;

    @Size(max = 500, message = "Summary must be at most 500 characters")
    @Schema(description = "One-line summary of the additional project.", example = "Grafana dashboards for the home rack")
    private String summary;

    @Size(max = 255, message = "Tech stack must be at most 255 characters")
    @Schema(description = "Free-form tech stack label.", example = "Grafana, Prometheus, Docker")
    private String techStack;

    @URL(message = "Live URL must be a valid URL")
    @Size(max = 512, message = "Live URL must be at most 512 characters")
    @Schema(description = "URL to the live deployment, if any.", example = "https://example.com")
    private String liveUrl;

    @URL(message = "Repository URL must be a valid URL")
    @Size(max = 512, message = "Repository URL must be at most 512 characters")
    @Schema(description = "URL to the project's code repository, if any.", example = "https://github.com/user/project")
    private String repoUrl;

    @Size(max = 512, message = "Blog post URL must be at most 512 characters")
    @Schema(description = "URL to a blog post / article / write-up about the project, if any.", example = "https://example.com/blog/project")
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


    @Schema(description = "Controls the visibility of this entry on the public portfolio and in exports.", defaultValue = "true")
    private boolean visible = true;

    @Schema(description = "The order in which this entry should be displayed. Lower numbers appear first.", defaultValue = "0")
    private Integer displayOrder = 0;
}
