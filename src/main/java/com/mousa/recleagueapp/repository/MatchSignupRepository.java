package com.mousa.recleagueapp.repository;

import com.mousa.recleagueapp.model.MatchSignup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MatchSignupRepository extends JpaRepository<MatchSignup, Long> {
    List<MatchSignup> findByMatchIdOrderBySignedUpAtAsc(Long matchId);
    Optional<MatchSignup> findByMatchIdAndPlayerId(Long matchId, Integer playerId);
    int countByMatchId(Long matchId);
}
