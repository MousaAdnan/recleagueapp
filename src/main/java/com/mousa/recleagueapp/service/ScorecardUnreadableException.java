package com.mousa.recleagueapp.service;

/** The photo itself is the problem — the message tells the user what to change about it. */
public class ScorecardUnreadableException extends RuntimeException {
    public ScorecardUnreadableException(String message) { super(message); }
}
