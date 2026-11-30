package com.forkmyfolio.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Phase 1 (multi-format profiles): one row per (owner, format, section),
 * carrying the section's inclusion flag and its render/sort order. The master
 * user is mapped read-only so the composite key stays a plain LONG column.
 */
@Entity
@Table(name = "presentation_section_config")
@IdClass(PresentationSectionConfigKey.class)
@Getter
@Setter
@NoArgsConstructor
public class PresentationSectionConfig {

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Id
    @Column(name = "format", nullable = false, length = 16)
    private String format;

    @Id
    @Column(name = "section_key", nullable = false, length = 32)
    private String sectionKey;

    @Column(name = "inclusion", nullable = false, length = 16)
    private String inclusion = "INCLUDE";

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private User user;
}
