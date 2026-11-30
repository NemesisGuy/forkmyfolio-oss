package com.forkmyfolio.service.pdf;

import com.forkmyfolio.model.enums.ExportMode;
import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Phase 1 (multi-format profiles): immutable resolution of one owner's
 * presentation configuration for one format. Passed through the EXISTING
 * export pipeline (never a second exporter) so preview and download are the
 * same code path.
 *
 * <p>
 * {@link #defaults()} is deliberately identical to today's behaviour: FULL
 * mode, every section enabled in canonical order, no per-item overrides and
 * no PDF-template override. Every pre-existing caller keeps using that value,
 * which is what makes existing exports byte-for-byte unchanged.
 *
 * <p>
 * NAG-01 (DBR): a pure value object; defensive copies of every collection and
 * no entity access.
 */
public record PresentationContext(
        PresentationFormat format,
        ExportMode mode,
        Map<String, Boolean> sectionIncluded,
        List<String> sectionOrder,
        Map<String, ItemVisibility> itemVisibility,
        String pdfTemplateOverride) {

    /** Canonical section order — mirrors {@code ExportPreferences.SECTION_KEYS}. */
    public static final List<String> CANONICAL_SECTION_ORDER = List.of(
            "summary", "experience", "projects", "skills",
            "qualifications", "testimonials", "contact");

    public PresentationContext {
        format = format == null ? PresentationFormat.FULL : format;
        mode = mode == null ? ExportMode.FULL : mode;
        sectionIncluded = sectionIncluded == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(sectionIncluded));
        sectionOrder = sectionOrder == null || sectionOrder.isEmpty()
                ? CANONICAL_SECTION_ORDER
                : List.copyOf(sectionOrder);
        itemVisibility = itemVisibility == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(itemVisibility));
        if (pdfTemplateOverride != null && pdfTemplateOverride.isBlank()) {
            pdfTemplateOverride = null;
        }
    }

    /** The safe default: identical to the export behaviour before Phase 1. */
    public static PresentationContext defaults() {
        Map<String, Boolean> included = new LinkedHashMap<>();
        for (String section : CANONICAL_SECTION_ORDER) {
            included.put(section, Boolean.TRUE);
        }
        return new PresentationContext(PresentationFormat.FULL, ExportMode.FULL,
                included, CANONICAL_SECTION_ORDER, Map.of(), null);
    }

    /** True only when every field equals the safe pre-Phase-1 default. */
    public boolean isDefault() {
        return format == PresentationFormat.FULL
                && mode == ExportMode.FULL
                && sectionIncluded.size() == CANONICAL_SECTION_ORDER.size()
                && CANONICAL_SECTION_ORDER.stream().allMatch(key -> Boolean.TRUE.equals(sectionIncluded.get(key)))
                && CANONICAL_SECTION_ORDER.equals(sectionOrder)
                && itemVisibility.isEmpty()
                && (pdfTemplateOverride == null || pdfTemplateOverride.isBlank());
    }

    /** Fail-open section lookup: an unknown key stays enabled. */
    public boolean isSectionIncluded(String sectionKey) {
        if (sectionKey == null) {
            return true;
        }
        return sectionIncluded.getOrDefault(sectionKey, Boolean.TRUE);
    }

    /** Stable key for the per-item tri-state map. */
    public static String itemKey(String itemType, UUID itemUuid) {
        return itemType + ":" + itemUuid;
    }

    /** Fail-open item lookup: an unmapped item inherits. */
    public ItemVisibility visibility(String itemType, UUID itemUuid) {
        if (itemUuid == null) {
            return ItemVisibility.INHERIT;
        }
        return itemVisibility.getOrDefault(itemKey(itemType, itemUuid), ItemVisibility.INHERIT);
    }

    /** Configured section order with unknown/duplicate keys removed and the rest appended. */
    public List<String> effectiveSectionOrder() {
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (String key : sectionOrder) {
            if (CANONICAL_SECTION_ORDER.contains(key)) {
                seen.put(key, Boolean.TRUE);
            }
        }
        for (String key : CANONICAL_SECTION_ORDER) {
            seen.putIfAbsent(key, Boolean.TRUE);
        }
        return List.copyOf(seen.keySet());
    }
}
