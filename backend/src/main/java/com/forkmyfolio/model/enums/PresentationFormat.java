package com.forkmyfolio.model.enums;

/**
 * Phase 1 (multi-format profiles): the three independently configurable
 * presentation formats of a single profile. This is deliberately a NEW enum —
 * {@link ExportMode} continues to describe the render mode (FULL/BRIEF) of a
 * generated document and is not replaced.
 */
public enum PresentationFormat {

    /** The public website (SSR portfolio). */
    WEBSITE,
    /** Concise resume export. */
    BRIEF,
    /** Complete resume export. */
    FULL;

    /**
     * Tolerant parser for persisted/stored values. Unknown or missing values
     * fall back to {@link #FULL}, the historical export behaviour (fail open —
     * a malformed setting must never lose content).
     */
    public static PresentationFormat parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return FULL;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException malformed) {
            return FULL;
        }
    }
}
