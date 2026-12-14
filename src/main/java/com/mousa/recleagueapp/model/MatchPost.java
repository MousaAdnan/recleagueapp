package com.mousa.recleagueapp.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A comment or memorable moment on a match. Never returned directly: see PostView. */
@Entity
@Table(name = "match_posts")
public class MatchPost {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "match_id", nullable = false)
    private Long matchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    private PostKind kind;

    @Column(name = "body", nullable = false, length = 1000)
    private String body;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "player_id")
    private Player player;

    /** Supabase user id of a member author; null for guests. Never sent to clients. */
    @Column(name = "author_user_id", length = 64)
    private String authorUserId;

    @Column(name = "author_name", nullable = false, length = 60)
    private String authorName;

    @Column(name = "guest", nullable = false)
    private boolean guest;

    /** SHA-256 of a guest's edit token. Never sent to clients. */
    @Column(name = "edit_token_hash", length = 64)
    private String editTokenHash;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected MatchPost() {}

    public MatchPost(Long matchId, PostKind kind, String body, Player player, String authorUserId,
                     String authorName, boolean guest, String editTokenHash, LocalDateTime createdAt) {
        this.matchId = matchId;
        this.kind = kind;
        this.body = body;
        this.player = player;
        this.authorUserId = authorUserId;
        this.authorName = authorName;
        this.guest = guest;
        this.editTokenHash = editTokenHash;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getMatchId() { return matchId; }
    public PostKind getKind() { return kind; }
    public String getBody() { return body; }
    public Player getPlayer() { return player; }
    public String getAuthorUserId() { return authorUserId; }
    public String getAuthorName() { return authorName; }
    public boolean isGuest() { return guest; }
    public String getEditTokenHash() { return editTokenHash; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
