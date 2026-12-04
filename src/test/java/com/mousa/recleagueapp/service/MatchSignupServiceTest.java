package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.SignupView;
import com.mousa.recleagueapp.dto.WithdrawalResult;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.model.SignupStatus;
import com.mousa.recleagueapp.repository.MatchPlayerStatsRepository;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.MatchSignupRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import com.mousa.recleagueapp.support.PostgresTestcontainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class MatchSignupServiceTest {

    @Autowired MatchSignupService service;
    @Autowired MatchRepository matches;
    @Autowired PlayerRepository players;
    @Autowired MatchSignupRepository signups;
    @Autowired MatchPlayerStatsRepository stats;

    @BeforeEach
    void clean() {
        signups.deleteAll();
        stats.deleteAll();
        matches.deleteAll();
        players.deleteAll();
    }

    @Test
    void signupsPastCapacityAreWaitlistedInOrder() {
        Match match = match(3);
        List<Player> p = players(5);

        for (Player player : p) service.signUp(match.getId(), player.getId());

        List<SignupView> list = service.list(match.getId());
        assertThat(list).extracting(SignupView::status).containsExactly(
                SignupStatus.CONFIRMED, SignupStatus.CONFIRMED, SignupStatus.CONFIRMED,
                SignupStatus.WAITLISTED, SignupStatus.WAITLISTED);
        assertThat(list).extracting(v -> v.player().getName())
                .containsExactly("P1", "P2", "P3", "P4", "P5");
        assertThat(list).extracting(SignupView::waitlistPosition)
                .containsExactly(null, null, null, 1, 2);
    }

    @Test
    void signUpReportsWaitlistPosition() {
        Match match = match(2);
        List<Player> p = players(4);

        assertThat(service.signUp(match.getId(), p.get(0).getId()).status()).isEqualTo(SignupStatus.CONFIRMED);
        assertThat(service.signUp(match.getId(), p.get(1).getId()).waitlistPosition()).isNull();
        SignupView third = service.signUp(match.getId(), p.get(2).getId());
        SignupView fourth = service.signUp(match.getId(), p.get(3).getId());

        assertThat(third.status()).isEqualTo(SignupStatus.WAITLISTED);
        assertThat(third.waitlistPosition()).isEqualTo(1);
        assertThat(fourth.waitlistPosition()).isEqualTo(2);
    }

    @Test
    void duplicateSignupIsRejectedWithConflict() {
        Match match = match(16);
        Player p = players(1).get(0);
        service.signUp(match.getId(), p.getId());

        assertThatThrownBy(() -> service.signUp(match.getId(), p.getId()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(service.list(match.getId())).hasSize(1);
    }

    @Test
    void duplicateSignupWhileWaitlistedIsAlsoRejected() {
        Match match = match(2);
        List<Player> p = players(3);
        for (Player player : p) service.signUp(match.getId(), player.getId());

        assertThatThrownBy(() -> service.signUp(match.getId(), p.get(2).getId()))
                .isInstanceOf(ApiException.class);
        assertThat(service.list(match.getId())).hasSize(3);
    }

    @Test
    void removingAConfirmedPlayerPromotesTheEarliestWaitlisted() {
        Match match = match(2);
        List<Player> p = players(4); // P1,P2 confirmed; P3,P4 waitlisted
        for (Player player : p) service.signUp(match.getId(), player.getId());

        WithdrawalResult result = service.withdraw(match.getId(), p.get(0).getId());

        assertThat(result.removed().player().getName()).isEqualTo("P1");
        assertThat(result.promoted()).extracting(v -> v.player().getName()).containsExactly("P3");
        assertThat(result.promoted().get(0).promotedAt()).isNotNull();

        List<SignupView> list = service.list(match.getId());
        assertThat(list).extracting(v -> v.player().getName()).containsExactly("P2", "P3", "P4");
        assertThat(list).extracting(SignupView::status).containsExactly(
                SignupStatus.CONFIRMED, SignupStatus.CONFIRMED, SignupStatus.WAITLISTED);
        assertThat(list.get(2).waitlistPosition()).isEqualTo(1);
    }

    @Test
    void removingAWaitlistedPlayerPromotesNobodyAndShiftsTheQueue() {
        Match match = match(2);
        List<Player> p = players(5); // P3,P4,P5 waitlisted
        for (Player player : p) service.signUp(match.getId(), player.getId());

        WithdrawalResult result = service.withdraw(match.getId(), p.get(2).getId());

        assertThat(result.promoted()).isEmpty();
        List<SignupView> list = service.list(match.getId());
        assertThat(list).extracting(v -> v.player().getName()).containsExactly("P1", "P2", "P4", "P5");
        assertThat(list).extracting(SignupView::waitlistPosition).containsExactly(null, null, 1, 2);
    }

    @Test
    void removingFromAMatchThatIsNotFullPromotesNobody() {
        Match match = match(4);
        List<Player> p = players(2);
        for (Player player : p) service.signUp(match.getId(), player.getId());

        assertThat(service.withdraw(match.getId(), p.get(0).getId()).promoted()).isEmpty();
        assertThat(service.list(match.getId())).hasSize(1);
    }

    @Test
    void removingSomeoneWhoIsNotSignedUpIs404() {
        Match match = match(4);
        Player p = players(1).get(0);
        assertThatThrownBy(() -> service.withdraw(match.getId(), p.getId()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void raisingCapacityPromotesFromTheWaitlistInOrder() {
        Match match = match(2);
        List<Player> p = players(5);
        for (Player player : p) service.signUp(match.getId(), player.getId());

        List<SignupView> promoted = service.updateCapacity(match.getId(), 4);

        assertThat(promoted).extracting(v -> v.player().getName()).containsExactly("P3", "P4");
        assertThat(service.list(match.getId())).extracting(SignupView::status).containsExactly(
                SignupStatus.CONFIRMED, SignupStatus.CONFIRMED, SignupStatus.CONFIRMED,
                SignupStatus.CONFIRMED, SignupStatus.WAITLISTED);
    }

    @Test
    void loweringCapacityBelowConfirmedIsRefused() {
        Match match = match(4);
        List<Player> p = players(3);
        for (Player player : p) service.signUp(match.getId(), player.getId());

        assertThatThrownBy(() -> service.updateCapacity(match.getId(), 2))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(matches.findById(match.getId()).orElseThrow().getCapacity()).isEqualTo(4);
    }

    @Test
    void confirmedPlayerIdsExcludesTheWaitlist() {
        Match match = match(2);
        List<Player> p = players(3);
        for (Player player : p) service.signUp(match.getId(), player.getId());

        assertThat(service.confirmedPlayerIds(match.getId()))
                .containsExactly(p.get(0).getId(), p.get(1).getId());
    }

    @Test
    void concurrentSignupsNeverOverfillTheMatch() throws Exception {
        // Many players hitting "sign up" at once for a few spots. Without the row lock on
        // the match, two requests can both count a free spot and both take it.
        int capacity = 4;
        int contenders = 30;
        List<Player> p = players(contenders);
        ExecutorService pool = Executors.newFixedThreadPool(contenders);
        try {
            for (int round = 0; round < 5; round++) {
                Match match = match(capacity);
                CountDownLatch start = new CountDownLatch(1);
                List<Future<SignupView>> futures = new ArrayList<>();
                for (Player player : p) {
                    futures.add(pool.submit(() -> {
                        start.await();
                        return service.signUp(match.getId(), player.getId());
                    }));
                }
                start.countDown();
                for (Future<SignupView> f : futures) f.get(30, TimeUnit.SECONDS);

                assertThat(signups.countByMatchIdAndStatus(match.getId(), SignupStatus.CONFIRMED))
                        .isEqualTo(capacity);
                assertThat(signups.countByMatchIdAndStatus(match.getId(), SignupStatus.WAITLISTED))
                        .isEqualTo(contenders - capacity);
                assertThat(service.list(match.getId()))
                        .extracting(SignupView::waitlistPosition)
                        .filteredOn(pos -> pos != null)
                        .hasSize(contenders - capacity)
                        .doesNotHaveDuplicates();
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void unknownMatchOrPlayerIs404() {
        Match match = match(4);
        assertThatThrownBy(() -> service.signUp(999_999L, 1)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.signUp(match.getId(), 999_999)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(999_999L)).isInstanceOf(ApiException.class);
    }

    private Match match(int capacity) {
        Match m = new Match();
        m.setStartTime(LocalDateTime.now().plusDays(3));
        m.setCapacity(capacity);
        return matches.save(m);
    }

    private List<Player> players(int n) {
        List<Player> out = new ArrayList<>();
        for (int i = 1; i <= n; i++) out.add(players.save(new Player("P" + i)));
        return out;
    }
}
