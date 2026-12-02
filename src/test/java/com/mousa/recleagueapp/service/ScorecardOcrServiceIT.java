package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.ScorecardParseResponse;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.PlayerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Runs the whole pipeline against the real sample photo. Needs a Cloud Vision key, so it
 * is skipped unless one is present:
 *
 *   GOOGLE_VISION_API_KEY=... ./mvnw test -Dtest=ScorecardOcrServiceIT
 *
 * It prints the full reading before asserting, so a failure shows what was actually read.
 */
@EnabledIfEnvironmentVariable(named = "GOOGLE_VISION_API_KEY", matches = ".+")
class ScorecardOcrServiceIT {

    private static final Path SAMPLE = Path.of("Scorecard example.JPG");

    /** Includes 'Noman', which the card prints as NUMAN, to exercise fuzzy matching. */
    private static final List<String> ROSTER =
            List.of("Izum", "Ali Nagi", "Shamoon", "Akbar", "Salman", "Noman", "Hamza", "Faras");

    @Test
    void readsTheSampleScorecard() throws Exception {
        PlayerRepository players = mock(PlayerRepository.class);
        when(players.findAll()).thenReturn(roster());

        ScorecardOcrService service = new ScorecardOcrService(
                players,
                new GoogleVisionClient(System.getenv("GOOGLE_VISION_API_KEY")),
                new ScorecardTableParser(),
                new ImageScaler());

        ScorecardParseResponse result = service.parse(Files.readAllBytes(SAMPLE), "image/jpeg");

        System.out.println("── Scorecard ─────────────────────────────────────────────");
        System.out.printf("date=%s  home=%s (%s skins)  away=%s (%s skins)  winner=%s%n",
                result.matchDateTime(), result.homeTotal(), result.homeSkins(),
                result.awayTotal(), result.awaySkins(), result.winningSide());
        System.out.printf("%-12s %-5s %4s %5s %5s %5s %5s  %-6s %s%n",
                "NAME", "SIDE", "RS", "OB", "RC", "WKT", "C", "CONF", "MATCH");
        for (ScorecardParseResponse.ParsedRow r : result.rows()) {
            System.out.printf("%-12s %-5s %4s %5s %5s %5s %5s  %-6s %s%n",
                    r.playerName(), r.side(), r.runs(), r.oversBowled(), r.runsConceded(),
                    r.wickets(), r.contributions(), r.confidence(),
                    r.matchType() + (r.matchedName() == null ? "" : " -> " + r.matchedName()));
        }
        result.warnings().forEach(w -> System.out.println("! " + w));
        System.out.println("──────────────────────────────────────────────────────────");

        // Values legible in the sample photo.
        assertThat(result.homeTotal()).isEqualTo(166);
        assertThat(result.awayTotal()).isEqualTo(136);
        assertThat(result.homeSkins()).isEqualTo(4);
        assertThat(result.awaySkins()).isEqualTo(1);
        assertThat(result.winningSide()).isEqualTo("HOME");

        assertThat(result.rows()).noneMatch(r -> r.playerName().equalsIgnoreCase("EXTRA"));
        assertThat(result.rows()).allMatch(r -> r.side() != null);

        // HAMAD, top of the home summary table: 25 runs, 2 overs, 2 conceded, 2 wickets, 23 pts.
        ScorecardParseResponse.ParsedRow hamad = row(result, "HAMAD");
        assertThat(hamad.side()).isEqualTo("HOME");
        assertThat(hamad.runs()).isEqualTo(25);
        assertThat(hamad.oversBowled()).isEqualTo(2.0);
        assertThat(hamad.runsConceded()).isEqualTo(2);
        assertThat(hamad.wickets()).isEqualTo(2);
        assertThat(hamad.contributions()).isEqualTo(23);

        // USMAN, top of the away table.
        ScorecardParseResponse.ParsedRow usman = row(result, "USMAN");
        assertThat(usman.side()).isEqualTo("AWAY");
        assertThat(usman.runs()).isEqualTo(20);
        assertThat(usman.contributions()).isEqualTo(16);

        // Negative contributions must survive: YOUSUF (away) is -18.
        assertThat(row(result, "YOUSUF").contributions()).isEqualTo(-18);

        // NUMAN on the card is 'Noman' in the roster.
        ScorecardParseResponse.ParsedRow numan = row(result, "NUMAN");
        assertThat(numan.playerId()).isNotNull();
        assertThat(numan.matchedName()).isEqualTo("Noman");
    }

    private ScorecardParseResponse.ParsedRow row(ScorecardParseResponse result, String name) {
        return result.rows().stream()
                .filter(r -> r.playerName().equalsIgnoreCase(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No row for " + name + " in "
                        + result.rows().stream().map(ScorecardParseResponse.ParsedRow::playerName).toList()));
    }

    private List<Player> roster() {
        return ROSTER.stream().map(name -> {
            Player p = new Player(name);
            p.setId(ROSTER.indexOf(name) + 1);
            return p;
        }).toList();
    }
}
