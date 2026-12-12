package com.mousa.recleagueapp.model;

import jakarta.persistence.*;

/** One player's place on a published team sheet for a match. */
@Entity
@Table(name = "match_team_assignments", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"match_id", "player_id"})
})
public class MatchTeamAssignment {

    public static final String TEAM_A = "A";
    public static final String TEAM_B = "B";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "match_id", nullable = false)
    private Long matchId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @Column(name = "team", nullable = false, length = 1)
    private String team;

    protected MatchTeamAssignment() {}

    public MatchTeamAssignment(Long matchId, Player player, String team) {
        this.matchId = matchId;
        this.player = player;
        this.team = team;
    }

    public Long getId() { return id; }
    public Long getMatchId() { return matchId; }
    public Player getPlayer() { return player; }
    public String getTeam() { return team; }
}
