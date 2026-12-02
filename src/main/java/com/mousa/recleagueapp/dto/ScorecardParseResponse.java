package com.mousa.recleagueapp.dto;

import java.util.List;

/**
 * What the scan endpoint hands back: the card's contents, plus each row resolved against
 * the existing roster so the UI can pre-select players. Nothing is persisted — the user
 * reviews these rows and confirms before anything is written.
 */
public record ScorecardParseResponse(
        String matchDateTime,
        Integer homeTotal,
        Integer awayTotal,
        Integer homeSkins,
        Integer awaySkins,
        /** "HOME", "AWAY" or "TIE" — the frontend pairs this with the match's team names. */
        String winningSide,
        boolean summaryTruncated,
        /** Things a human should check, from the model and from our own row validation. */
        List<String> warnings,
        List<ParsedRow> rows
) {
    /** How confidently the name on the card was resolved to a roster player. */
    public enum MatchType {
        /** Identical once case and punctuation are ignored. */
        EXACT,
        /** Close enough to be the same person, but worth confirming. */
        FUZZY,
        /** No roster player is close — the UI offers to create one. */
        NONE
    }

    public record ParsedRow(
            String playerName,
            Integer playerId,
            String matchedName,
            MatchType matchType,
            /** "HOME" or "AWAY" as printed on the card. */
            String side,
            Integer runs,
            Integer wickets,
            Integer runsConceded,
            Double oversBowled,
            Integer contributions,
            String confidence
    ) {}
}
