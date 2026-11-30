package com.forkmyfolio.model;

import com.forkmyfolio.model.enums.PresentationFormat;

/** DTO-free command for one changed-only section update. */
public record SectionUpdateCommand(
        PresentationFormat format,
        String sectionKey,
        boolean included,
        int sortOrder) {
}
