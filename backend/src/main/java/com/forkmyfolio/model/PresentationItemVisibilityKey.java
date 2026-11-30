package com.forkmyfolio.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** Composite key of {@link PresentationItemVisibility}. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PresentationItemVisibilityKey implements Serializable {
    private Long userId;
    private String itemType;
    private String itemUuid;
}
