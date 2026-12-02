package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.ScorecardExtraction;
import com.mousa.recleagueapp.service.GoogleVisionClient.Word;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Exercises the table reconstruction against synthetic OCR output shaped like a real
 * Spawtz card, including the perspective skew a phone photo introduces.
 */
class ScorecardTableParserTest {

    private final ScorecardTableParser parser = new ScorecardTableParser();

    /** Rows tilt down to the right, the way a hand-held photo of a page does. */
    private static final double SKEW = 0.02;

    private static final double LEFT_TABLE_X = 100;
    private static final double RIGHT_TABLE_X = 520;
    private static final double COLUMN_GAP = 55;

    private final List<Word> words = new ArrayList<>();

    private void word(String text, double x, double y) {
        double skewed = y + x * SKEW;
        words.add(new Word(text, x, skewed - 10, x + Math.max(14, text.length() * 9), skewed + 10));
    }

    /** Lays out "NAME 25 2 2 2 1.0 23" across the seven columns of one table. */
    private void row(double tableX, double y, String name, String... cells) {
        word(name, tableX, y);
        for (int i = 0; i < cells.length; i++) {
            word(cells[i], tableX + 130 + i * COLUMN_GAP, y);
        }
    }

    private void header(double tableX, double y, String side) {
        word(side, tableX, y - 40);
        word("Team", tableX + 60, y - 40);
        row(tableX, y, "Name", "RS", "OB", "RC", "Wkts", "Econ", "C");
    }

    private void standardCard() {
        word("Date/Time:", 100, 50);
        word("05", 210, 50);
        word("September", 250, 50);
        word("2026,", 360, 50);
        word("11:11", 420, 50);

        row(100, 150, "Home", "Team", "33", "40", "43", "14", "36", "166", "(4", "skins)");
        row(100, 200, "Away", "Team", "52", "15", "24", "10", "35", "136", "(1", "skins)");

        header(LEFT_TABLE_X, 900, "Home");
        header(RIGHT_TABLE_X, 900, "Away");
    }

    @Test
    void readsBothTablesAssigningColumnsInOrder() {
        standardCard();
        row(LEFT_TABLE_X,  940, "HAMAD",  "25", "2", "2",  "2", "1.0",  "23");
        row(LEFT_TABLE_X,  980, "JALAL",  "27", "2", "21", "0", "10.5", "6");
        row(RIGHT_TABLE_X, 940, "USMAN",  "20", "2", "4",  "2", "2.0",  "16");
        row(RIGHT_TABLE_X, 980, "NUMAN",  "32", "2", "24", "0", "12.0", "8");

        ScorecardExtraction result = parser.parse(words);

        assertThat(result.matchDateTime()).isEqualTo("05 September 2026, 11:11");
        assertThat(result.homeTotal()).isEqualTo(166);
        assertThat(result.homeSkins()).isEqualTo(4);
        assertThat(result.awayTotal()).isEqualTo(136);
        assertThat(result.awaySkins()).isEqualTo(1);

        assertThat(result.rows()).extracting(ScorecardExtraction.Row::playerName)
                .containsExactlyInAnyOrder("HAMAD", "JALAL", "USMAN", "NUMAN");

        ScorecardExtraction.Row hamad = row(result, "HAMAD");
        assertThat(hamad.side()).isEqualTo("HOME");
        assertThat(hamad.runs()).isEqualTo(25);
        assertThat(hamad.oversBowled()).isEqualTo(2.0);
        assertThat(hamad.runsConceded()).isEqualTo(2);
        assertThat(hamad.wickets()).isEqualTo(2);
        assertThat(hamad.contributions()).isEqualTo(23);
        assertThat(hamad.confidence()).isEqualTo("HIGH");

        assertThat(row(result, "USMAN").side()).isEqualTo("AWAY");
        assertThat(row(result, "NUMAN").side()).isEqualTo("AWAY");
    }

    @Test
    void keepsNegativeContributions() {
        standardCard();
        row(RIGHT_TABLE_X, 940, "YOUSUF", "0", "2", "18", "0", "9.0", "-18");

        assertThat(row(parser.parse(words), "YOUSUF").contributions()).isEqualTo(-18);
    }

    @Test
    void rejoinsAMinusSignSplitOffByOcr() {
        standardCard();
        // Vision sometimes emits "-" and "18" as separate words.
        word("MUSA", RIGHT_TABLE_X, 940);
        word("7",   RIGHT_TABLE_X + 130, 940);
        word("2",   RIGHT_TABLE_X + 185, 940);
        word("16",  RIGHT_TABLE_X + 240, 940);
        word("1",   RIGHT_TABLE_X + 295, 940);
        word("8.0", RIGHT_TABLE_X + 350, 940);
        word("-",   RIGHT_TABLE_X + 405, 940);
        word("9",   RIGHT_TABLE_X + 420, 940);

        assertThat(row(parser.parse(words), "MUSA").contributions()).isEqualTo(-9);
    }

    @Test
    void neverEmitsTheExtraRowAsAPlayer() {
        standardCard();
        row(LEFT_TABLE_X, 940, "EXTRA", "11", "2", "23", "1", "11.5", "-12");
        row(LEFT_TABLE_X, 980, "HAMZA", "18", "2", "17", "2", "8.5",  "1");

        assertThat(parser.parse(words).rows())
                .extracting(ScorecardExtraction.Row::playerName)
                .containsExactly("HAMZA");
    }

    @Test
    void flagsARowWhoseEconomyDoesNotReconcile() {
        standardCard();
        // 21 conceded off 2 overs is 10.5, not 99.9 — one of the three was misread.
        row(LEFT_TABLE_X, 940, "JALAL", "27", "2", "21", "0", "99.9", "6");

        ScorecardExtraction result = parser.parse(words);

        assertThat(row(result, "JALAL").confidence()).isEqualTo("LOW");
        assertThat(result.notes()).anyMatch(n -> n.contains("JALAL") && n.contains("economy"));
    }

    @Test
    void flagsARowWithMissingColumns() {
        standardCard();
        row(LEFT_TABLE_X, 940, "RAFAY", "7", "2");   // cropped by the edge of the photo

        ScorecardExtraction result = parser.parse(words);

        ScorecardExtraction.Row rafay = row(result, "RAFAY");
        assertThat(rafay.confidence()).isEqualTo("LOW");
        assertThat(rafay.runs()).isEqualTo(7);
        assertThat(rafay.wickets()).isNull();
        assertThat(rafay.contributions()).isNull();
        assertThat(result.summaryTruncated()).isTrue();
    }

    @Test
    void reportsWhenOnlyOneTableIsInFrame() {
        word("Date/Time:", 100, 50);
        header(LEFT_TABLE_X, 900, "Home");
        row(LEFT_TABLE_X, 940, "HAMAD", "25", "2", "2", "2", "1.0", "23");

        ScorecardExtraction result = parser.parse(words);

        assertThat(result.rows()).hasSize(1);
        assertThat(result.summaryTruncated()).isTrue();
        assertThat(result.notes()).anyMatch(n -> n.contains("Only one summary table"));
    }

    @Test
    void explainsItselfWhenTheSummaryTablesAreNotInThePhoto() {
        word("Date/Time:", 100, 50);
        row(100, 150, "Home", "Team", "33", "40", "43", "14", "36", "166", "(4", "skins)");

        assertThatThrownBy(() -> parser.parse(words))
                .isInstanceOf(ScorecardUnreadableException.class)
                .hasMessageContaining("bottom");
    }

    private ScorecardExtraction.Row row(ScorecardExtraction result, String name) {
        return result.rows().stream()
                .filter(r -> r.playerName().equalsIgnoreCase(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No row for " + name + " in "
                        + result.rows().stream().map(ScorecardExtraction.Row::playerName).toList()));
    }
}
