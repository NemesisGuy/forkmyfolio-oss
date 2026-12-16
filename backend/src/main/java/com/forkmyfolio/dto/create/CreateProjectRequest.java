package com.forkmyfolio.dto.create;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Data
@Schema(name = "CreateProjectRequest", description = "Data required to create a new project.")
public class CreateProjectRequest {

    @NotBlank(message = "Project title cannot be blank")
    @Size(min = 3, max = 100, message = "Project title must be between 3 and 100 characters")
    private String title;

    @NotBlank(message = "Project description cannot be blank")
    @Size(min = 10, max = 2000, message = "Project description must be between 10 and 2000 characters")
    private String description;

    @URL(message = "Repository URL must be a valid URL")
    private String repoUrl;

    @URL(message = "Live URL must be a valid URL")
    private String liveUrl;

    @URL(message = "Blog post URL must be a valid URL")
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
     * Accepted for old clients and old backups; when {@code images} is
     * absent it is parsed into the ordered image list. No @URL here —
     * a multi-URL string is not a single URL (validation is per-image
     * on {@code images}).
     */
    @Size(max = 4096, message = "Joined image URLs must be at most 4096 characters")
    private String imageUrl;

    /** §27l: ordered hero image URLs (preferred); each validated as a URL. */
    @Size(max = 50, message = "At most 50 images per project")
    private java.util.List<@URL(message = "Each image must be a valid URL") String> images;

    @URL(message = "Media URL must be a valid URL")
    private String mediaUrl;

    @Schema(description = "Controls the visibility of this project on the public portfolio.", defaultValue = "true")
    private boolean visible = true;

    @Schema(description = "The order in which this project should be displayed. Lower numbers appear first.", defaultValue = "0")
    private Integer displayOrder = 0;

    @Schema(description = "A set of skill names to associate with this project. New skills will be created if they don't exist globally.", example = "[\"Java\", \"Spring Boot\", \"PostgreSQL\"]")
    private Set<String> skills = new HashSet<>();

    @Schema(description = "Structured key-features bullets; list order = display order. Max 255 chars each.", example = "[\"Sub-second resume PDF generation\"]")
    @Size(max = 12, message = "A project can have at most 12 key features")
    private List<@NotBlank(message = "Key feature cannot be blank") @Size(max = 255, message = "Key feature must be at most 255 characters") String> keyFeatures = new ArrayList<>();
}