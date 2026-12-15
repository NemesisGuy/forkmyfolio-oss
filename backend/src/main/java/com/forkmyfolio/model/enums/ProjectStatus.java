package com.forkmyfolio.model.enums;

/**
 * Project lifecycle status (audit §27f). Null on a project means
 * "not specified" — the attribute is entirely optional.
 */
public enum ProjectStatus {
    PLANNED,
    ONGOING,
    PROTOTYPE,
    BETA,
    COMPLETED,
    ARCHIVED
}
