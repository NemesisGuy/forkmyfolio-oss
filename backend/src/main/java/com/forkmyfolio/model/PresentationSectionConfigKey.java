package com.forkmyfolio.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** Composite key of {@link PresentationSectionConfig}. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PresentationSectionConfigKey implements Serializable {
    private Long userId;
    private String format;
    private String sectionKey;
}
