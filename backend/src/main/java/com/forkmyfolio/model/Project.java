package com.forkmyfolio.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.validator.constraints.URL;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.forkmyfolio.model.enums.LicenseType;
import com.forkmyfolio.model.enums.OwnershipType;
import com.forkmyfolio.model.enums.ProjectStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Represents a project in a user's portfolio.
 */
@Entity
@Table(name = "projects")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "uuid")
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({ "hibernateLazyInitializer", "handler" })
public class Project {

    /**
     * Unique identifier for the project.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "uuid", nullable = false, updatable = false, unique = true)
    private UUID uuid;

    /**
     * Title of the project. Cannot be blank.
     */
    @NotBlank(message = "Project title cannot be blank")
    @Size(min = 3, max = 100, message = "Project title must be between 3 and 100 characters")
    @Column(nullable = false)
    private String title;

    /**
     * Detailed description of the project.
     * Stored as TEXT for longer content.
     */
    @NotBlank(message = "Project description cannot be blank")
    @Size(min = 10, max = 2000, message = "Project description must be between 10 and 2000 characters")
    @Column(columnDefinition = "TEXT")
    private String description;

    /**
     * The skills and technologies used in the project.
     * This establishes a many-to-many relationship with the Skill entity,
     * replacing the old plain text techStack.
     */
    /**
     * Phase 7.4 (§11): @BatchSize batches the per-project skill loads on the
     * public portfolio / export listing paths into IN-clause queries (N+1
     * hardening; behavior-preserving).
     */
    @BatchSize(size = 10)
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "project_skills", joinColumns = @JoinColumn(name = "project_id"), inverseJoinColumns = @JoinColumn(name = "skill_id"))
    // FIX: Removed @JsonManagedReference. This annotation is not suitable for
    // ManyToMany relationships
    // and was causing an InvalidDefinitionException during startup when
    // deserializing skills.
    // The manual DTO mappers already handle the relationship correctly, preventing
    // serialization loops.
    private Set<Skill> skills = new HashSet<>();

    /**
     * URL to the project's code repository (e.g., GitHub, GitLab).
     * Must be a valid URL format.
     */
    @URL(message = "Repository URL must be a valid URL")
    private String repoUrl;

    /**
     * URL to the live deployment of the project, if available.
     * Must be a valid URL format.
     */
    @URL(message = "Live URL must be a valid URL")
    private String liveUrl;

    /** Blog post / article / write-up about this project (§27f). */
    @URL(message = "Blog post URL must be a valid URL")
    private String blogPostUrl;

    /**
     * §27g: featured projects render as full cards on the public projects
     * page; non-featured projects collapse into the compact link list when
     * ANY featured project exists (no featured = all cards, legacy behaviour).
     */
    @Column(nullable = false)
    private boolean featured = false;

    // --- Attribute groups (§27f, all optional) ---

    /** Lifecycle status (PLANNED…ARCHIVED). */
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private ProjectStatus status;

    /** Optional project period. */
    private LocalDate startedAt;
    private LocalDate endedAt;

    /** License / distribution terms. */
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private LicenseType licenseType;

    @URL(message = "License URL must be a valid URL")
    private String licenseUrl;

    /** Personal / employer / client / community ownership. */
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private OwnershipType ownershipType;

    /** Display-formatted scale figure, e.g. "50k+" ("12k weekly users"). */
    @Size(max = 64)
    private String activeUsers;

    /** Automated test count (optional stat). */
    private Integer testCount;

    /** Test coverage percent 0–100 (optional stat). */
    private Integer coveragePercent;

    /** Optional performance/benchmark note, e.g. "p95 < 200ms at 1k RPS". */
    @Size(max = 512)
    private String performanceNote;

    /** Optional short architecture summary. */
    @Size(max = 512)
    private String architectureNote;

    /** §27h: comma-joined ArchitectureStyle names (multi-valued style classification). */
    @Size(max = 255)
    private String architectureStyles;

    /**
     * §27l: compatibility shadow of the ordered {@link #images} list —
     * the comma-joined projection maintained on every write so older
     * builds, exports and backups (which only know this field) keep
     * working. The child table is authoritative; per-URL validation
     * happens on {@code images[].url}, not here.
     */
    @Column(length = 4096)
    private String imageUrl;

    /**
     * §27l: ordered hero images (one-to-many). List replace on save =
     * reorder + orphan removal, mirroring {@link #keyFeatures}.
     */
    @BatchSize(size = 10)
    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    private List<ProjectImage> images = new ArrayList<>();

    /**
     * URL to a rich media resource (Video/GIF/YouTube).
     * Must be a valid URL format.
     */
    @URL(message = "Media URL must be a valid URL")
    @Column(length = 2048)
    private String mediaUrl;

    /**
     * The user who owns this project.
     * This establishes a many-to-one relationship with the User entity.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * Flag to control the visibility of this project on the public portfolio.
     */
    @Column(nullable = false)
    private boolean visible = true;

    /**
     * The order in which this project should be displayed on the portfolio.
     * Lower numbers appear first.
     */
    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    /**
     * Timestamp of when the project was created.
     * Automatically set by Hibernate.
     */
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Timestamp of when the project was last updated.
     * Automatically set by Hibernate on update.
     */
    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Phase 7.4 (§6): structured key-features bullets, in display order.
     * Cleaner than embedding Markdown bullets inside the description (see V9).
     * Owned collection: list replace = reorder + orphan removal.
     */
    /**
     * Phase 7.4 (§11): @BatchSize turns the classic N+1 on this collection
     * into batched IN-clause loads (e.g. public portfolio / export mappings
     * touch keyFeatures for every project of a user).
     */
    @BatchSize(size = 10)
    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    private List<KeyFeature> keyFeatures = new ArrayList<>();

    @PrePersist
    public void prePersist() {
        if (uuid == null) {
            uuid = UUID.randomUUID();
        }
    }

}