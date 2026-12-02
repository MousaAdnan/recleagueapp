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
    /** An organiser published (or replaced) the team sheet for a match. */
    TEAMS_PUBLISHED,
    SCORECARD_SCANNED,
    STATS_SAVED,
    MEMBER_JOINED,
    MEMBER_ROLE_CHANGED,
    MEMBER_REMOVED,
    INVITE_ROTATED,
    /** An organiser removed someone else's comment or moment. */
    POST_DELETED,
    PLAYER_RENAMED,
    PLAYER_DELETED,
    /** An organiser corrected or removed one stat row. */
    STATS_EDITED
}
