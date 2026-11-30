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
 * Phase 1 (multi-format profiles): one row per (owner, item type, item UUID)
 * carrying three independent tri-state flags. Absence of a row means INHERIT;
 * the V15 migration explicitly backfills every existing item with INHERIT.
 */
@Entity
@Table(name = "presentation_item_visibility")
@IdClass(PresentationItemVisibilityKey.class)
@Getter
@Setter
@NoArgsConstructor
public class PresentationItemVisibility {

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Id
    @Column(name = "item_type", nullable = false, length = 24)
    private String itemType;

    @Id
    @Column(name = "item_uuid", nullable = false, length = 36)
    private String itemUuid;

    @Column(name = "website_visibility", nullable = false, length = 16)
    private String websiteVisibility = "INHERIT";

    @Column(name = "brief_visibility", nullable = false, length = 16)
    private String briefVisibility = "INHERIT";

    @Column(name = "full_visibility", nullable = false, length = 16)
    private String fullVisibility = "INHERIT";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private User user;
}
