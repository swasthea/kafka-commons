// Copyright (c) 2023 Orglance Technologies LLP. All rights reserved.
package com.swasthea.kafka.event;

/**
 * String constants for every domain event type in the Swasthea platform.
 *
 * <p>Add new constants here when new event types are introduced.
 * Keep the naming convention: {DOMAIN}_{VERB_PAST_TENSE}.
 */
public final class EventType {

    // ── Encounter events ───────────────────────────────────────────────────
    public static final String ENCOUNTER_CREATED        = "ENCOUNTER_CREATED";
    public static final String ENCOUNTER_STATUS_CHANGED = "ENCOUNTER_STATUS_CHANGED";

    // ── Billing events ─────────────────────────────────────────────────────
    public static final String BILLING_CHARGE_CREATED   = "BILLING_CHARGE_CREATED";
    public static final String CHARGE_ITEM              = "CHARGE_ITEM";
    public static final String OT_COMPLETED             = "OT_COMPLETED";

    // ── Procedure & Clinical events ─────────────────────────────────────────
    public static final String PROCEDURE_ORDERED         = "PROCEDURE_ORDERED";
    public static final String PROCEDURE_ORDER_CANCELLED = "PROCEDURE_ORDER_CANCELLED";

    private EventType() { /* constants-only class */ }
}
