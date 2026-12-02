package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.ScorecardExtraction;
import com.mousa.recleagueapp.service.GoogleVisionClient.Word;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rebuilds the two summary tables at the bottom of a Spawtz scorecard from loose OCR words.
 *
 * OCR gives us text and boxes but no table structure, so the structure has to be inferred.
 * Two properties of this card make that reliable:
 *
 *  - Every player row is a name followed by exactly six numbers in a fixed order
 *    (RS, OB, RC, Wkts, Econ, C), so columns are assigned by left-to-right order rather
 *    than by absolute x position. Ordering survives the perspective skew of a phone photo;
 *    absolute positions do not.
 *  - Econ is printed as RC/OB, which gives every row a self-check for free. A row that
 *    fails it was misread, and gets flagged rather than silently saved.
 */
@Component
public class ScorecardTableParser {

    /** Two boxes are on the same line when their vertical spans overlap by this much. */
    private static final double LINE_OVERLAP = 0.4;

    /** Tolerance when checking Econ against RC/OB, to absorb the card's own rounding. */
    private static final double ECON_TOLERANCE = 0.15;

    private static final Pattern NUMBER = Pattern.compile("^-?\\d+(?:\\.\\d+)?$");
    private static final Pattern DATE_TIME =
            Pattern.compile("(\\d{1,2}\\s+\\p{L}+\\s+\\d{4},?\\s*\\d{1,2}:\\d{2})");

    public ScorecardExtraction parse(List<Word> words) {
        if (words.isEmpty()) {
            throw new ScorecardUnreadableException(
                    "No text was found in that image — check the photo is in focus and the right way up.");
        }

        List<Line> lines = groupIntoLines(words);
        List<String> notes = new ArrayList<>();

        List<Word> econHeaders = words.stream()
                .filter(w -> w.text().equalsIgnoreCase("Econ"))
                .sorted(Comparator.comparingDouble(Word::centerX))
                .toList();

        if (econHeaders.isEmpty()) {
            throw new ScorecardUnreadableException(
                    "Could not find the summary tables on that scorecard — make sure the bottom "
                            + "of the card, with the Name / RS / OB / RC / Wkts / Econ / C columns, is in the photo.");
        }

        List<Region> regions = tableRegions(lines, econHeaders, words);

        List<ScorecardExtraction.Row> rows = new ArrayList<>();
        boolean truncated = false;

        for (Region region : regions) {
            rows.addAll(readTable(lines, region.header(), region.minX(), region.maxX(), region.side(), notes));
        }

        if (regions.size() == 1) {
            notes.add("Only one summary table was visible in this photo — the other team's rows are missing.");
            truncated = true;
        } else if (regions.size() > 2) {
            notes.add("Found more column headers than expected; check the rows below carefully.");
        }

        if (rows.isEmpty()) {
            throw new ScorecardUnreadableException(
                    "Found the summary tables but could not read any player rows from them — try a "
                            + "sharper or closer photo of the bottom of the card.");
        }

        Totals home = readTotals(lines, "home");
        Totals away = readTotals(lines, "away");

        // The photo cutting off mid-table is the common failure, so say so plainly.
        if (rows.stream().anyMatch(r -> "LOW".equals(r.confidence()))) {
            truncated = truncated || rows.stream()
                    .anyMatch(r -> r.runs() == null || r.contributions() == null);
        }

        return new ScorecardExtraction(
                readDateTime(lines),
                home.total(), away.total(),
                home.skins(), away.skins(),
                truncated,
                notes,
                rows);
    }

    /** One summary table: its Econ header, the x band it occupies, and which team it is. */
    private record Region(Word header, double minX, double maxX, String side) {}

    /**
     * Works out the x band belonging to each table.
     *
     * The boundary is taken from the "Name" column headers, not from the midpoint between
     * the two Econ headers: the tables are not the same width, so a midpoint can fall
     * inside the right-hand table and steal its first few columns.
     */
    private List<Region> tableRegions(List<Line> lines, List<Word> econHeaders, List<Word> words) {
        Word firstEcon = econHeaders.get(0);
        List<Double> boundaries = new ArrayList<>();

        for (Line line : lines) {
            if (!line.contains(firstEcon)) {
                continue;
            }
            line.within(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY).stream()
                    .filter(w -> w.text().equalsIgnoreCase("Name"))
                    .forEach(w -> boundaries.add(w.left()));
            break;
        }

        List<Region> regions = new ArrayList<>();
        boolean usable = boundaries.size() == econHeaders.size();

        for (int i = 0; i < econHeaders.size(); i++) {
            Word header = econHeaders.get(i);
            double minX;
            double maxX;
            if (usable) {
                minX = boundaries.get(i);
                maxX = i + 1 < boundaries.size() ? boundaries.get(i + 1) : Double.POSITIVE_INFINITY;
            } else {
                // No "Name" headers read — fall back to splitting between Econ headers.
                minX = i == 0 ? Double.NEGATIVE_INFINITY
                        : (econHeaders.get(i - 1).centerX() + header.centerX()) / 2;
                maxX = i + 1 < econHeaders.size()
                        ? (header.centerX() + econHeaders.get(i + 1).centerX()) / 2
                        : Double.POSITIVE_INFINITY;
            }
            regions.add(new Region(header, minX, maxX, sideFor(header, minX, maxX, words)));
        }
        return regions;
    }

    // ── Reading one summary table ────────────────────────────────────────────

    private List<ScorecardExtraction.Row> readTable(List<Line> lines, Word header,
                                                    double minX, double maxX,
                                                    String side, List<String> notes) {
        List<ScorecardExtraction.Row> rows = new ArrayList<>();

        for (Line line : lines) {
            // Data rows sit below the header row of their own table.
            if (line.centerY() <= header.bottom()) {
                continue;
            }
            List<Word> cells = line.within(minX, maxX);
            if (cells.isEmpty()) {
                continue;
            }
            parseRow(cells, side, notes).ifPresent(rows::add);
        }
        return rows;
    }

    private Optional<ScorecardExtraction.Row> parseRow(List<Word> cells, String side, List<String> notes) {
        List<String> tokens = mergeStrayMinusSigns(cells);

        // Name is the leading non-numeric text; the numbers follow it.
        List<String> nameParts = new ArrayList<>();
        List<Double> numbers = new ArrayList<>();
        for (String token : tokens) {
            if (isNumber(token)) {
                numbers.add(Double.parseDouble(token));
            } else if (numbers.isEmpty()) {
                nameParts.add(token);
            } else {
                // Stray text after the numbers began — a smudge or a stray mark.
                return Optional.empty();
            }
        }

        String name = String.join(" ", nameParts).trim();
        if (name.isEmpty() || numbers.isEmpty()) {
            return Optional.empty();
        }
        if (isHeaderish(name) || isExtras(name)) {
            return Optional.empty();
        }

        // Columns in printed order: RS, OB, RC, Wkts, Econ, C.
        Integer runs         = intAt(numbers, 0);
        Double  overs        = doubleAt(numbers, 1);
        Integer conceded     = intAt(numbers, 2);
        Integer wickets      = intAt(numbers, 3);
        Double  economy      = doubleAt(numbers, 4);
        Integer contributions = intAt(numbers, 5);

        String confidence = "HIGH";
        if (numbers.size() != 6) {
            confidence = "LOW";
            notes.add("%s: read %d of the 6 expected columns — check this row."
                    .formatted(name, numbers.size()));
        } else if (!economyReconciles(conceded, overs, economy)) {
            confidence = "LOW";
            notes.add("%s: runs conceded (%s) over overs (%s) does not match the printed economy of %s — check this row."
                    .formatted(name, conceded, plain(overs), plain(economy)));
        }

        return Optional.of(new ScorecardExtraction.Row(
                name, side, runs, overs, conceded, wickets, economy, contributions, confidence));
    }

    /**
     * Econ is RC/OB on the card. If our reading of those three cells agrees, the whole row
     * almost certainly landed in the right columns.
     */
    private boolean economyReconciles(Integer conceded, Double overs, Double economy) {
        if (conceded == null || overs == null || economy == null) {
            return true;  // Nothing to check against.
        }
        if (overs == 0.0) {
            return economy == 0.0;
        }
        return Math.abs((conceded / overs) - economy) <= ECON_TOLERANCE;
    }

    /** OCR sometimes splits "-18" into "-" and "18"; contributions are often negative. */
    private List<String> mergeStrayMinusSigns(List<Word> cells) {
        List<String> raw = cells.stream()
                .sorted(Comparator.comparingDouble(Word::centerX))
                .map(w -> w.text().replace('–', '-').replace('—', '-').trim())
                .filter(t -> !t.isEmpty())
                .toList();

        List<String> merged = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            String token = raw.get(i);
            if (token.equals("-") && i + 1 < raw.size() && isNumber(raw.get(i + 1))) {
                merged.add("-" + raw.get(i + 1));
                i++;
            } else {
                merged.add(token);
            }
        }
        return merged;
    }

    // ── Header block: date and the skins totals ──────────────────────────────

    private record Totals(Integer total, Integer skins) {}

    /** Reads e.g. "Home Team 33 40 43 14 36 166 (4 skins)" into 166 and 4. */
    private Totals readTotals(List<Line> lines, String team) {
        for (Line line : lines) {
            String text = line.text().toLowerCase(Locale.ROOT);
            if (!text.startsWith(team + " team")) {
                continue;
            }
            List<Integer> numbers = new ArrayList<>();
            for (String token : line.text().split("\\s+")) {
                String cleaned = token.replaceAll("[^0-9-]", "");
                if (!cleaned.isEmpty() && isNumber(cleaned)) {
                    numbers.add((int) Double.parseDouble(cleaned));
                }
            }
            // Five skin scores, then the total, then the bracketed skins won.
            if (numbers.size() >= 7) {
                return new Totals(numbers.get(5), numbers.get(6));
            }
            if (numbers.size() == 6) {
                return new Totals(numbers.get(5), null);
            }
        }
        return new Totals(null, null);
    }

    private String readDateTime(List<Line> lines) {
        for (Line line : lines) {
            Matcher matcher = DATE_TIME.matcher(line.text());
            if (matcher.find()) {
                return matcher.group(1).trim();
            }
        }
        return null;
    }

    /**
     * Works out whether a table is the home or away one from its own label.
     *
     * The search is confined to the table's x band. Anchoring on the Econ header alone is
     * not enough: Econ sits at the table's right edge, so the *next* table's label is often
     * physically closer than the table's own.
     */
    private String sideFor(Word header, double minX, double maxX, List<Word> words) {
        String banded = nearestLabel(header, words, minX, maxX);
        if (banded != null) {
            return banded;
        }
        return nearestLabel(header, words, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
    }

    private String nearestLabel(Word header, List<Word> words, double minX, double maxX) {
        String best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Word word : words) {
            String text = word.text().toLowerCase(Locale.ROOT);
            boolean home = text.equals("home");
            boolean away = text.equals("away");
            if (!home && !away) {
                continue;
            }
            if (word.centerY() > header.centerY()) {
                continue;  // Labels sit above their table.
            }
            if (word.centerX() < minX || word.centerX() >= maxX) {
                continue;
            }
            double distance = Math.hypot(word.centerX() - header.centerX(),
                                         header.centerY() - word.centerY());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = home ? "HOME" : "AWAY";
            }
        }
        return best;
    }

    // ── Line grouping ────────────────────────────────────────────────────────

    /**
     * Groups words into visual lines by vertical overlap rather than by a y threshold.
     * A photographed page is never perfectly square to the camera, so a row's left and
     * right ends can differ in y by more than a line height; overlap handles that, a
     * fixed threshold does not.
     */
    private List<Line> groupIntoLines(List<Word> words) {
        List<Word> sorted = new ArrayList<>(words);
        sorted.sort(Comparator.comparingDouble(Word::centerY));

        List<Line> lines = new ArrayList<>();
        for (Word word : sorted) {
            Line target = null;
            for (Line line : lines) {
                if (line.overlaps(word)) {
                    target = line;
                    break;
                }
            }
            if (target == null) {
                target = new Line();
                lines.add(target);
            }
            target.add(word);
        }
        lines.sort(Comparator.comparingDouble(Line::centerY));
        return lines;
    }

    private static final class Line {
        private final List<Word> words = new ArrayList<>();
        private double top = Double.MAX_VALUE;
        private double bottom = -Double.MAX_VALUE;

        void add(Word word) {
            words.add(word);
            top = Math.min(top, word.top());
            bottom = Math.max(bottom, word.bottom());
        }

        boolean overlaps(Word word) {
            double overlap = Math.min(bottom, word.bottom()) - Math.max(top, word.top());
            double reference = Math.min(bottom - top, word.height());
            return reference > 0 && overlap > LINE_OVERLAP * reference;
        }

        double centerY() { return (top + bottom) / 2; }

        boolean contains(Word word) {
            return words.contains(word);
        }

        List<Word> within(double minX, double maxX) {
            return words.stream()
                    .filter(w -> w.centerX() >= minX && w.centerX() < maxX)
                    .sorted(Comparator.comparingDouble(Word::centerX))
                    .toList();
        }

        String text() {
            return words.stream()
                    .sorted(Comparator.comparingDouble(Word::centerX))
                    .map(Word::text)
                    .reduce((a, b) -> a + " " + b)
                    .orElse("");
        }
    }

    // ── Small helpers ────────────────────────────────────────────────────────

    private boolean isNumber(String token) {
        return NUMBER.matcher(token).matches();
    }

    /** The column headers themselves land in the scan; they are not players. */
    private boolean isHeaderish(String name) {
        String n = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return n.equals("name") || n.equals("rs") || n.equals("ob") || n.equals("rc")
                || n.equals("wkts") || n.equals("econ") || n.equals("total")
                || n.equals("hometeam") || n.equals("awayteam");
    }

    private boolean isExtras(String name) {
        String n = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return n.equals("extra") || n.equals("extras");
    }

    private Integer intAt(List<Double> numbers, int index) {
        Double value = doubleAt(numbers, index);
        return value == null ? null : (int) Math.round(value);
    }

    private Double doubleAt(List<Double> numbers, int index) {
        return index < numbers.size() ? numbers.get(index) : null;
    }

    private String plain(Double value) {
        if (value == null) return "blank";
        return value == Math.rint(value) ? String.valueOf((long) (double) value) : String.valueOf(value);
    }
}
