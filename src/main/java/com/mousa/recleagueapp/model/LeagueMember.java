package com.mousa.recleagueapp.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "league_members", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"league_id", "user_id"})
})
public class LeagueMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "league_id", nullable = false)
    private Long leagueId;

    /** Supabase user id (the access token's {@code sub}). Never sent to the public. */
    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "display_name", nullable = false, length = 60)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 10)
    private LeagueRole role;

    @Column(name = "joined_at", nullable = false)
    private LocalDateTime joinedAt;

    protected LeagueMember() {}

    public LeagueMember(Long leagueId, String userId, String email, String displayName,
                        LeagueRole role, LocalDateTime joinedAt) {
        this.leagueId = leagueId;
        this.userId = userId;
        this.email = email;
        this.displayName = displayName;
        this.role = role;
        this.joinedAt = joinedAt;
    }

    public Long getId() { return id; }
    public Long getLeagueId() { return leagueId; }
    public String getUserId() { return userId; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public LeagueRole getRole() { return role; }
    public void setRole(LeagueRole role) { this.role = role; }
    public LocalDateTime getJoinedAt() { return joinedAt; }
}
