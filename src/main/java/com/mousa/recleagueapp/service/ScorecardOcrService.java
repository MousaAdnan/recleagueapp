package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.ScorecardExtraction;
import com.mousa.recleagueapp.dto.ScorecardParseResponse;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.PlayerRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Turns a photo of a scorecard into draft stat rows: OCR the image, rebuild the summary
 * tables, then resolve each name against the roster.
 *
 * Nothing here writes to the database — the caller reviews the rows and confirms first.
 */
@Service
public class ScorecardOcrService {

    /**
     * Longest edge we send to Vision. Deliberately generous: the summary tables are the
     * smallest print on the card, and shrinking the photo is the quickest way to make them
     * unreadable. This only exists to keep a giant flatbed scan inside Vision's request
     * limit — an ordinary phone photo passes through untouched.
     */
    private static final int MAX_IMAGE_EDGE = 4000;

    private final PlayerRepository playerRepository;
    private final GoogleVisionClient vision;
    private final ScorecardTableParser parser;
    private final ImageScaler imageScaler;

    public ScorecardOcrService(PlayerRepository playerRepository,
                               GoogleVisionClient vision,
                               ScorecardTableParser parser,
                               ImageScaler imageScaler) {
        this.playerRepository = playerRepository;
        this.vision = vision;
        this.parser = parser;
        this.imageScaler = imageScaler;
    }

    public boolean isConfigured() {
        return vision.isConfigured();
    }

    public ScorecardParseResponse parse(byte[] imageBytes, String contentType) {
        List<Player> roster = playerRepository.findAll();

        ImageScaler.Scaled scaled = imageScaler.shrinkToFit(imageBytes, contentType, MAX_IMAGE_EDGE);
        ScorecardExtraction extraction = parser.parse(vision.detectWords(scaled.bytes()));

        return resolve(extraction, roster);
    }

    // ── Assembling the response ──────────────────────────────────────────────

    private ScorecardParseResponse resolve(ScorecardExtraction extraction, List<Player> roster) {
        List<ScorecardParseResponse.ParsedRow> rows = new ArrayList<>();
        for (ScorecardExtraction.Row row : extraction.rows()) {
            rows.add(matchRow(row, roster));
        }

        List<String> warnings = new ArrayList<>(extraction.notes());
        if (extraction.summaryTruncated()) {
            warnings.add("The summary tables look cropped in this photo — check nobody is missing.");
        }

        return new ScorecardParseResponse(
                extraction.matchDateTime(),
                extraction.homeTotal(),
                extraction.awayTotal(),
                extraction.homeSkins(),
                extraction.awaySkins(),
                winningSide(extraction),
                extraction.summaryTruncated(),
                warnings,
                rows);
    }

    private String winningSide(ScorecardExtraction extraction) {
        Integer home = extraction.homeSkins();
        Integer away = extraction.awaySkins();
        if (home == null || away == null) {
            // Fall back to runs if the skins counts were unreadable.
            home = extraction.homeTotal();
            away = extraction.awayTotal();
        }
        if (home == null || away == null) {
            return null;
        }
        if (home.intValue() == away.intValue()) {
            return "TIE";
        }
        return home > away ? "HOME" : "AWAY";
    }

    // ── Roster matching ──────────────────────────────────────────────────────

    private ScorecardParseResponse.ParsedRow matchRow(ScorecardExtraction.Row row, List<Player> roster) {
        String normalised = normalise(row.playerName());

        Player exact = null;
        Player closest = null;
        int closestDistance = Integer.MAX_VALUE;

        for (Player player : roster) {
            String candidate = normalise(player.getName());
            if (candidate.equals(normalised)) {
                exact = player;
                break;
            }
            int distance = editDistance(normalised, candidate);
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = player;
            }
        }

        Player matched;
        ScorecardParseResponse.MatchType matchType;
        if (exact != null) {
            matched = exact;
            matchType = ScorecardParseResponse.MatchType.EXACT;
        } else if (closest != null && closestDistance <= fuzzyTolerance(normalised)) {
            matched = closest;
            matchType = ScorecardParseResponse.MatchType.FUZZY;
        } else {
            matched = null;
            matchType = ScorecardParseResponse.MatchType.NONE;
        }

        return new ScorecardParseResponse.ParsedRow(
                row.playerName().trim(),
                matched == null ? null : matched.getId(),
                matched == null ? null : matched.getName(),
                matchType,
                row.side(),
                row.runs(),
                row.wickets(),
                row.runsConceded(),
                row.oversBowled(),
                row.contributions(),
                row.confidence());
    }

    /** Short names cannot absorb as many typos before they turn into a different player. */
    private int fuzzyTolerance(String name) {
        if (name.length() <= 4) return 1;
        if (name.length() <= 8) return 2;
        return 3;
    }

    private String normalise(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Standard Levenshtein distance, two-row variant. */
    private int editDistance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }
}
