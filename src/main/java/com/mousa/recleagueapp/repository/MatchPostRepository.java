package com.mousa.recleagueapp.repository;

import com.mousa.recleagueapp.model.MatchPost;
import com.mousa.recleagueapp.model.PostKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MatchPostRepository extends JpaRepository<MatchPost, Long> {

    List<MatchPost> findByMatchIdAndKindOrderByCreatedAtAscIdAsc(Long matchId, PostKind kind);

    Optional<MatchPost> findByIdAndMatchIdAndKind(Long id, Long matchId, PostKind kind);

    long countByMatchId(Long matchId);

    @Modifying(flushAutomatically = true)
    @Query("delete from MatchPost p where p.matchId = :matchId")
    int deleteByMatchId(@Param("matchId") Long matchId);
}
