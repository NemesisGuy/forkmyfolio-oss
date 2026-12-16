package com.forkmyfolio.model;

import jakarta.persistence.*;
import org.hibernate.validator.constraints.URL;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/**
 * §27l: a single ordered hero image belonging to a Project. Replaces the
 * pre-1.4.8.15 design where up to N comma-joined URLs were crammed into
 * the single {@code image_url} varchar (JPA default 255 chars ≈ 3 URLs).
 * Mirrors {@link KeyFeature}: owned collection, list order = displayOrder,
 * orphanRemoval via the owning Project.
 */
@Entity
@Table(name = "project_images")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "uuid")
public class ProjectImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "uuid", nullable = false, updatable = false, unique = true)
    private UUID uuid;

    /**
     * The image URL itself (one URL per row — validated individually,
     * unlike the legacy joined string).
     */
    @URL(message = "Image URL must be a valid URL")
    @Column(nullable = false, length = 2048)
    private String url;

    /**
     * Ordering within the owning project's image list.
     * Lower numbers appear first; re-assigned from the list index on save.
     */
    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    /**
     * The owning project.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @PrePersist
    public void prePersist() {
        if (uuid == null) {
            uuid = UUID.randomUUID();
        }
    }
}
