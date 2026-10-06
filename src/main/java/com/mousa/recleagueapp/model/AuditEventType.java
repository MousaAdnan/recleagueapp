package com.mousa.recleagueapp.model;

public enum AuditEventType {
    MATCH_CREATED,
    SIGNUP_CONFIRMED,
    SIGNUP_WAITLISTED,
    SIGNUP_WITHDRAWN,
    /** A waitlisted player moved into a spot without anyone doing it by hand. */
    SIGNUP_PROMOTED,
    CAPACITY_CHANGED,
    TEAMS_GENERATED,
    SCORECARD_SCANNED,
    STATS_SAVED
}
