package com.forkmyfolio.model.enums;

/**
 * Phase 1 (multi-format profiles): the tri-state visibility of one portfolio
 * item in one format. Absence of a persisted row means {@link #INHERIT}, which
 * reproduces today's behaviour for every existing item (F1 silent-unpublish
 * lesson: never infer a state from a missing row).
 */
public enum ItemVisibility {

    /** Explicitly included in this format. */
    INCLUDE,
    /** Explicitly excluded from this format. */
    EXCLUDE,
    /** No override: website uses the item's {@code visible} flag, exports include it. */
    INHERIT;

    /** Tolerant parser: unknown/missing values resolve to {@link #INHERIT}. */
    public static ItemVisibility parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return INHERIT;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException malformed) {
            return INHERIT;
        }
    }
}
