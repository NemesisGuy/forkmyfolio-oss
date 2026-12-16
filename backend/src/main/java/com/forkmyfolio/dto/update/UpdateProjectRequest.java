package com.forkmyfolio.dto.update;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

import java.util.List;
import java.util.Set;

@Data
@Schema(name = "UpdateProjectRequest", description = "Request body for updating an existing project.")
public class UpdateProjectRequest {

    @NotBlank(message = "Project title cannot be blank")
    @Size(min = 3, max = 100, message = "Project title must be between 3 and 100 characters")
    @Schema(description = "The title of the project.", example = "My Awesome App v2", requiredMode = Schema.RequiredMode.REQUIRED)
    private String title;

    @NotBlank(message = "Project description cannot be blank")
    @Size(min = 10, max = 2000, message = "Project description must be between 10 and 2000 characters")
    @Schema(description = "A detailed description of the project.", example = "This application now has more features...", requiredMode = Schema.RequiredMode.REQUIRED)
    private String description;

    @URL(message = "Repository URL must be a valid URL")
    @Schema(description = "URL to the project's code repository (e.g., GitHub).", example = "https://github.com/user/my-awesome-app")
    private String repoUrl;

    @URL(message = "Live URL must be a valid URL")
    @Schema(description = "URL to the live deployment of the project.", example = "https://my-awesome-app.com")
    private String liveUrl;

    @URL(message = "Blog post URL must be a valid URL")
    @Schema(description = "URL to a blog post / article / write-up about the project.", example = "https://example.com/blog/my-project")
    private String blogPostUrl;

    @Schema(description = "Whether this project is featured on the public projects page (§27g).")
    private Boolean featured;

    // §27f attribute groups (all optional).
    private com.forkmyfolio.model.enums.ProjectStatus status;
    private java.time.LocalDate startedAt;
    private java.time.LocalDate endedAt;
    private com.forkmyfolio.model.enums.LicenseType licenseType;

    @URL(message = "License URL must be a valid URL")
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


    /**
     * §27l: legacy joined form (comma/semicolon/newline-separated URLs).
     * Accepted for old clients; when {@code images} is absent it is
     * parsed into the ordered image list.
     */
    @Size(max = 4096, message = "Joined image URLs must be at most 4096 characters")
    @Schema(description = "Legacy joined image URLs (prefer images).", example = "https://cdn.images.com/my-awesome-app-v2.png")
    private String imageUrl;

    /** §27l: ordered hero image URLs (preferred); each validated as a URL. */
    @Size(max = 50, message = "At most 50 images per project")
    private java.util.List<@URL(message = "Each image must be a valid URL") String> images;

    @URL(message = "Media URL must be a valid URL")
    @Schema(description = "URL to a rich media resource (Video/GIF).", example = "https://vimeo.com/123456789")
    private String mediaUrl;

    @NotNull(message = "Visibility status cannot be null.")
    @Schema(description = "Whether the project is visible on the public portfolio.", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean visible;

    @NotNull(message = "Display order cannot be null.")
    @Schema(description = "The order in which to display this project.", example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer displayOrder;

    @Schema(description = "A set of Names for the skills used in this project.")
    private Set<String> skills;

    @Schema(description = "Structured key-features bullets; list order = display order. Max 255 chars each. Full list replaces the previous set (reorder supported).", example = "[\"Sub-second resume PDF generation\"]")
    @Size(max = 12, message = "A project can have at most 12 key features")
    private List<@NotBlank(message = "Key feature cannot be blank") @Size(max = 255, message = "Key feature must be at most 255 characters") String> keyFeatures;
}