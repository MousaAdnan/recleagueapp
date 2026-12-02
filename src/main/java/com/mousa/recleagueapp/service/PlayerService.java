package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.MatchSignup;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.MatchPlayerStatsRepository;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.MatchSignupRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import com.mousa.recleagueapp.util.PlainText;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** The roster: adding, renaming and (when it is safe) deleting players. */
@Service
public class PlayerService {

    public static final int NAME_MAX = 100;

    private final PlayerRepository players;
    private final MatchPlayerStatsRepository stats;
    private final MatchSignupRepository signups;
    private final MatchRepository matches;
    private final MatchSignupService signupService;
    private final AuditService audit;

    public PlayerService(PlayerRepository players, MatchPlayerStatsRepository stats, MatchSignupRepository signups,
                         MatchRepository matches, MatchSignupService signupService, AuditService audit) {
        this.players = players;
        this.stats = stats;
        this.signups = signups;
        this.matches = matches;
        this.signupService = signupService;
        this.audit = audit;
    }

    @Transactional
    public Player create(String name) {
        return players.save(new Player(PlainText.line(name, NAME_MAX, "Player name")));
    }

    @Transactional
    public Player rename(Integer id, String name) {
        Player p = players.findById(id).orElseThrow(() -> ApiException.notFound("Player not found"));
        String clean = PlainText.line(name, NAME_MAX, "Player name");
        if (!clean.equals(p.getName())) {
            String old = p.getName();
            p.setName(clean);
            audit.record(AuditEventType.PLAYER_RENAMED, null, id, AuditService.currentActor(),
                    truncate(old + " -> " + clean, 200));
        }
        return p;
    }

    /**
     * Deletes a player who has no recorded history. Their signups are withdrawn first, so
     * anyone waiting behind them is promoted; team sheets and moment tags go with them.
     */
    @Transactional
    public void delete(Integer id) {
        Player p = players.findById(id).orElseThrow(() -> ApiException.notFound("Player not found"));
        if (stats.existsByPlayerId(id)) {
            throw ApiException.conflict(p.getName() + " has match stats, so they stay on the roster. Rename them instead.");
        }
        if (matches.existsByMomId(id.longValue())) {
            throw ApiException.conflict(p.getName() + " is a man of the match, so they stay on the roster.");
        }
        List<MatchSignup> theirs = signups.findByPlayerId(id);
        for (MatchSignup s : theirs) {
            signupService.withdraw(s.getMatch().getId(), id);
        }
        players.delete(p);
        audit.record(AuditEventType.PLAYER_DELETED, null, id, AuditService.currentActor(), truncate(p.getName(), 200));
    }

    private static String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
