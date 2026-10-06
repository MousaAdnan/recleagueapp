package com.mousa.recleagueapp.dto;

import java.util.List;

/**
 * Raw contents of a scorecard, as reconstructed from OCR output and before any of it is
 * matched against the player roster.
 */
public record ScorecardExtraction(
        String matchDateTime,
        Integer homeTotal,
        Integer awayTotal,
        Integer homeSkins,
        Integer awaySkins,
        boolean summaryTruncated,
        List<String> notes,
        List<Row> rows
) {
    /** One player's row from a bottom summary table. */
    public record Row(
            String playerName,
            String side,
            Integer runs,
            Double oversBowled,
            Integer runsConceded,
            Integer wickets,
            /** Printed economy — used to verify the row was read correctly, never stored. */
            Double economy,
            Integer contributions,
            String confidence
    ) {}
}
