package com.forkmyfolio.model;

import com.forkmyfolio.model.enums.ExportMode;
import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;

import java.util.List;
import java.util.Map;

/**
 * DTO-free (NAG-01 Rule 2) domain view of an owner's presentation config.
 * The controller translates to/from the API DTO via {@code PresentationMapper}.
 */
public record PresentationConfigData(
        Map<String, FormatConfigData> formats,
        List<ItemVisibilityData> items) {

    public record FormatConfigData(
            List<SectionData> sections,
            ExportMode mode,
            String pdfTemplate) {
    }

    public record SectionData(
            PresentationFormat format,
            String sectionKey,
            boolean included,
            int sortOrder) {
    }

    public record ItemVisibilityData(
            String itemType,
            String itemUuid,
            String label,
            String description,
            ItemVisibility website,
            ItemVisibility brief,
            ItemVisibility full) {
    }
}
