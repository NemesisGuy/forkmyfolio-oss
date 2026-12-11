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

    @Schema(description = "Controls the visibility of this entry on the public portfolio and in exports.", defaultValue = "true")
    private boolean visible = true;

    @Schema(description = "The order in which this entry should be displayed. Lower numbers appear first.", defaultValue = "0")
    private Integer displayOrder = 0;
}
