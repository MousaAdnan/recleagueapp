package com.mousa.recleagueapp.repository;

import com.mousa.recleagueapp.model.MatchTeamAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MatchTeamAssignmentRepository extends JpaRepository<MatchTeamAssignment, Long> {

    /** A match's sheet in the order players were listed. */
    List<MatchTeamAssignment> findByMatchIdOrderByIdAsc(Long matchId);

    /** Runs straight away (not at flush), so a replacement sheet can be inserted after it. */
    @Modifying(flushAutomatically = true)
    @Query("delete from MatchTeamAssignment a where a.matchId = :matchId")
    int deleteByMatchId(@Param("matchId") Long matchId);

    @Modifying(flushAutomatically = true)
    @Query("delete from MatchTeamAssignment a where a.matchId = :matchId and a.player.id = :playerId")
    int deleteByMatchIdAndPlayerId(@Param("matchId") Long matchId, @Param("playerId") Integer playerId);
}
