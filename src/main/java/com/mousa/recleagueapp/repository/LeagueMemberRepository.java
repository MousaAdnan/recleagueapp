package com.mousa.recleagueapp.repository;

import com.mousa.recleagueapp.model.LeagueMember;
import com.mousa.recleagueapp.model.LeagueRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LeagueMemberRepository extends JpaRepository<LeagueMember, Long> {
    Optional<LeagueMember> findByLeagueIdAndUserId(Long leagueId, String userId);

    Optional<LeagueMember> findByIdAndLeagueId(Long id, Long leagueId);

    List<LeagueMember> findByLeagueIdOrderByJoinedAtAscIdAsc(Long leagueId);

    long countByLeagueIdAndRole(Long leagueId, LeagueRole role);
}
