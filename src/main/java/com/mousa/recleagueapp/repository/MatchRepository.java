package com.mousa.recleagueapp.repository;

import com.mousa.recleagueapp.model.Match;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MatchRepository extends JpaRepository<Match, Long> {

    /**
     * Loads a match with a row lock (SELECT ... FOR UPDATE). Every signup change takes this
     * lock first, so two people racing for the last spot are handled one after the other
     * and the match can never end up over capacity.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Match m where m.id = :id")
    Optional<Match> findByIdForUpdate(@Param("id") Long id);

    boolean existsByMomId(Long momId);
}
