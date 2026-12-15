package com.forkmyfolio.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.hibernate.validator.constraints.URL;

import com.forkmyfolio.model.enums.LicenseType;
import com.forkmyfolio.model.enums.OwnershipType;
import com.forkmyfolio.model.enums.ProjectStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * K2 (KNOWN_ISSUES §26b): a lightweight additional-projects entry — name,
 * one-line summary, tech stack and links only, for owners whose full
 * {@link Project} list is too heavy to show in full. Rendered compactly in
 * exports (Markdown + PDF) and on the public projects surface.
 */
@Entity
@Table(name = "additional_projects")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "uuid")
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({ "hibernateLazyInitializer", "handler" })
public class AdditionalProject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "uuid", nullable = false, updatable = false, unique = true, length = 36)
    private UUID uuid;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotBlank(message = "Additional project name cannot be blank")
    @Size(max = 255, message = "Additional project name must be at most 255 characters")
    @Column(nullable = false)
    private String name;

    @Size(max = 500, message = "Summary must be at most 500 characters")
    @Column(length = 500)
    private String summary;

    @Size(max = 255, message = "Tech stack must be at most 255 characters")
    @Column(name = "tech_stack")
    private String techStack;

    @URL(message = "Live URL must be a valid URL")
    @Size(max = 512, message = "Live URL must be at most 512 characters")
    @Column(name = "live_url", length = 512)
    private String liveUrl;

    @URL(message = "Repository URL must be a valid URL")
    @Size(max = 512, message = "Repository URL must be at most 512 characters")
    @Column(name = "repo_url", length = 512)
    private String repoUrl;

    /** Blog post / article / write-up about this project (§27f). */
    @Column(name = "blog_post_url", length = 512)
    private String blogPostUrl;

    // --- Attribute groups (§27f, all optional) ---

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private ProjectStatus status;

    private LocalDate startedAt;
    private LocalDate endedAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private LicenseType licenseType;

    @Column(length = 512)
    private String licenseUrl;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private OwnershipType ownershipType;

    @Column(length = 64)
    private String activeUsers;

    private Integer testCount;

    private Integer coveragePercent;

    @Column(length = 512)
    private String performanceNote;

    @Column(length = 512)
    private String architectureNote;

    /** §27h: comma-joined ArchitectureStyle names (multi-valued style classification). */
    @Column(length = 255)
    private String architectureStyles;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    @Column(nullable = false)
    private boolean visible = true;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (uuid == null) {
            uuid = UUID.randomUUID();
        }
    }
}
