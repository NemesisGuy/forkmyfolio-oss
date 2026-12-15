package com.forkmyfolio.model.enums;

/**
 * Architectural style of a project (audit §27h) — deliberately NOT the tech
 * stack (skills already cover libraries/frameworks). Multi-valued: a system
 * can be a modular monolith deployed on Kubernetes, etc. Stored comma-joined
 * in {@code architecture_styles}; the API exposes a list.
 */
public enum ArchitectureStyle {
    MONOLITH,
    MODULAR_MONOLITH,
    MICROSERVICES,
    DISTRIBUTED_SYSTEMS,
    LAYERED,
    CLEAN_ARCHITECTURE,
    HEXAGONAL,
    EVENT_DRIVEN,
    ASYNC,
    REALTIME,
    SERVERLESS,
    SERVICE_ORIENTED,
    CLIENT_SERVER,
    KUBERNETES
}
