package com.mousa.recleagueapp.repository;

import com.mousa.recleagueapp.model.AuditEvent;
import com.mousa.recleagueapp.model.AuditEventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    long countByTypeAndOccurredAtBetween(AuditEventType type, LocalDateTime from, LocalDateTime to);

    long countByTypeInAndActorAndOccurredAtBetween(List<AuditEventType> types, String actor,
                                                   LocalDateTime from, LocalDateTime to);

    long countByTypeInAndOccurredAtBetween(List<AuditEventType> types, LocalDateTime from, LocalDateTime to);

    @Query("select min(e.occurredAt) from AuditEvent e")
    Optional<LocalDateTime> firstEventAt();

    List<AuditEvent> findByMatchIdOrderByOccurredAtAscIdAsc(@Param("matchId") Long matchId);
}
