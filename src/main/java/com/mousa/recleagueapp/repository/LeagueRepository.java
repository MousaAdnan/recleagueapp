package com.mousa.recleagueapp.repository;

import com.mousa.recleagueapp.model.League;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LeagueRepository extends JpaRepository<League, Long> {
    Optional<League> findBySlug(String slug);

    /** Locks the league row so membership changes (e.g. the last-admin check) run one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from League l where l.id = :id")
    Optional<League> lockById(@Param("id") Long id);
}
