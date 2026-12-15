package com.forkmyfolio.model.enums;

/**
 * Category of a job-application note (audit hill climb, KNOWN_ISSUES §27d).
 * GENERAL is the historical behaviour (plain notes); the other three power
 * the structured "Company feedback" section in the details view — interview
 * debriefs and rejection reasons no longer have to hide inside generic notes.
 */
public enum NoteCategory {
    GENERAL,
    FEEDBACK,
    REJECTION,
    INTERVIEW
}
