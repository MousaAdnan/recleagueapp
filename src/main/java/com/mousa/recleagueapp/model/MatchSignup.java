package com.mousa.recleagueapp.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "match_signups", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"match_id", "player_id"})
})
public class MatchSignup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "match_id", nullable = false)
    private Match match;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @Column(name = "signed_up_at", nullable = false)
    private LocalDateTime signedUpAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SignupStatus status = SignupStatus.CONFIRMED;

    /** When this player moved off the waitlist; null if they were confirmed straight away. */
    @Column(name = "promoted_at")
    private LocalDateTime promotedAt;

    /** SHA-256 of the token that lets the player withdraw this signup themselves. */
    @JsonIgnore
    @Column(name = "cancel_token_hash", length = 64)
    private String cancelTokenHash;

    public MatchSignup() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Match getMatch() { return match; }
    public void setMatch(Match match) { this.match = match; }

    public Player getPlayer() { return player; }
    public void setPlayer(Player player) { this.player = player; }

    public LocalDateTime getSignedUpAt() { return signedUpAt; }
    public void setSignedUpAt(LocalDateTime signedUpAt) { this.signedUpAt = signedUpAt; }

    public SignupStatus getStatus() { return status; }
    public void setStatus(SignupStatus status) { this.status = status; }

    public LocalDateTime getPromotedAt() { return promotedAt; }
    public void setPromotedAt(LocalDateTime promotedAt) { this.promotedAt = promotedAt; }

    public String getCancelTokenHash() { return cancelTokenHash; }
    public void setCancelTokenHash(String cancelTokenHash) { this.cancelTokenHash = cancelTokenHash; }
}
