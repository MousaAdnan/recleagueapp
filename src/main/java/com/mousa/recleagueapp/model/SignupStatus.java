package com.mousa.recleagueapp.model;

public enum SignupStatus {
    /** Has one of the match's spots. */
    CONFIRMED,
    /** Signed up after the match filled; promoted in signup order when a spot opens. */
    WAITLISTED
}
