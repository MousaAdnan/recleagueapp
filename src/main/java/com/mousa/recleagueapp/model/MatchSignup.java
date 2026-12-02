package com.mousa.recleagueapp.model;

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

    @Column(name = "signed_up_at")
    private LocalDateTime signedUpAt;

    public MatchSignup() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Match getMatch() { return match; }
    public void setMatch(Match match) { this.match = match; }

    public Player getPlayer() { return player; }
    public void setPlayer(Player player) { this.player = player; }

    public LocalDateTime getSignedUpAt() { return signedUpAt; }
    public void setSignedUpAt(LocalDateTime signedUpAt) { this.signedUpAt = signedUpAt; }
}
