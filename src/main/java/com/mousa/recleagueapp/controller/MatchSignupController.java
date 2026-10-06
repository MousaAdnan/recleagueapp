package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.model.Match;
import com.mousa.recleagueapp.model.MatchSignup;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.MatchSignupRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
public class MatchSignupController {

    static final int MAX_PLAYERS = 16;

    private final MatchSignupRepository signupRepo;
    private final MatchRepository matchRepo;
    private final PlayerRepository playerRepo;

    public MatchSignupController(MatchSignupRepository signupRepo,
                                 MatchRepository matchRepo,
                                 PlayerRepository playerRepo) {
        this.signupRepo = signupRepo;
        this.matchRepo  = matchRepo;
        this.playerRepo = playerRepo;
    }

    @GetMapping("/matches/{matchId}/signups")
    public List<MatchSignup> getSignups(@PathVariable Long matchId) {
        return signupRepo.findByMatchIdOrderBySignedUpAtAsc(matchId);
    }

    @PostMapping("/matches/{matchId}/signups")
    public ResponseEntity<?> addSignup(@PathVariable Long matchId,
                                       @RequestBody Map<String, Integer> body) {
        Integer playerId = body.get("playerId");
        if (playerId == null) {
            return ResponseEntity.badRequest().body("playerId required");
        }

        Optional<Match> match = matchRepo.findById(matchId);
        if (match.isEmpty()) return ResponseEntity.notFound().build();

        Optional<Player> player = playerRepo.findById(playerId);
        if (player.isEmpty()) return ResponseEntity.notFound().build();

        if (signupRepo.findByMatchIdAndPlayerId(matchId, playerId).isPresent()) {
            return ResponseEntity.badRequest().body("Player already signed up");
        }

        if (signupRepo.countByMatchId(matchId) >= MAX_PLAYERS) {
            return ResponseEntity.badRequest().body("Match is full (" + MAX_PLAYERS + " players max)");
        }

        MatchSignup signup = new MatchSignup();
        signup.setMatch(match.get());
        signup.setPlayer(player.get());
        signup.setSignedUpAt(LocalDateTime.now());

        return ResponseEntity.ok(signupRepo.save(signup));
    }

    @DeleteMapping("/matches/{matchId}/signups/{playerId}")
    public ResponseEntity<Void> removeSignup(@PathVariable Long matchId,
                                             @PathVariable Integer playerId) {
        Optional<MatchSignup> signup = signupRepo.findByMatchIdAndPlayerId(matchId, playerId);
        if (signup.isEmpty()) return ResponseEntity.notFound().build();
        signupRepo.deleteById(signup.get().getId());
        return ResponseEntity.noContent().build();
    }
}
