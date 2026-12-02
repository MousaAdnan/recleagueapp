package com.mousa.recleagueapp.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "audit_events")
public class AuditEvent {

    /** Actor for things players did themselves, without logging in. */
    public static final String PLAYER = "player";
    /** Actor for things the app did on its own, like waitlist promotions. */
    public static final String SYSTEM = "system";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40)
    private AuditEventType type;

    @Column(name = "match_id")
    private Long matchId;

    @Column(name = "player_id")
    private Integer playerId;

    /** Organizer username, {@link #PLAYER}, or {@link #SYSTEM}. */
    @Column(name = "actor", nullable = false, length = 255)
    private String actor;

    @Column(name = "detail", length = 200)
    private String detail;

    protected AuditEvent() {}

    public AuditEvent(LocalDateTime occurredAt, AuditEventType type, Long matchId, Integer playerId,
                      String actor, String detail) {
        this.occurredAt = occurredAt;
        this.type = type;
        this.matchId = matchId;
        this.playerId = playerId;
        this.actor = actor;
        this.detail = detail;
    }

    public Long getId() { return id; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public AuditEventType getType() { return type; }
    public Long getMatchId() { return matchId; }
    public Integer getPlayerId() { return playerId; }
    public String getActor() { return actor; }
    public String getDetail() { return detail; }
}
