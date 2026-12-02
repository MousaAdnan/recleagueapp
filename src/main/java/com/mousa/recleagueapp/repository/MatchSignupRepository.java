package com.mousa.recleagueapp.repository;

import com.mousa.recleagueapp.model.MatchSignup;
import com.mousa.recleagueapp.model.SignupStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MatchSignupRepository extends JpaRepository<MatchSignup, Long> {
    List<MatchSignup> findByMatchIdOrderBySignedUpAtAsc(Long matchId);

    /** One status's queue for a match, in signup order (id breaks timestamp ties). */
    List<MatchSignup> findByMatchIdAndStatusOrderBySignedUpAtAscIdAsc(Long matchId, SignupStatus status);

    Optional<MatchSignup> findByMatchIdAndPlayerId(Long matchId, Integer playerId);

    long countByMatchIdAndStatus(Long matchId, SignupStatus status);

    void deleteByMatchId(Long matchId);

    List<MatchSignup> findByPlayerId(Integer playerId);
}
