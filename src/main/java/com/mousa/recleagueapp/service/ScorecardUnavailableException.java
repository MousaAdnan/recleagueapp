package com.mousa.recleagueapp.service;

/** Scanning is switched off or the OCR provider could not be reached — not the user's fault. */
public class ScorecardUnavailableException extends RuntimeException {
    public ScorecardUnavailableException(String message) { super(message); }
    public ScorecardUnavailableException(String message, Throwable cause) { super(message, cause); }
}
