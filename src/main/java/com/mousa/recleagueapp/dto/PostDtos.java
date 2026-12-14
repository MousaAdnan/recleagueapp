package com.mousa.recleagueapp.dto;

import com.mousa.recleagueapp.model.MatchPost;
import com.mousa.recleagueapp.model.Player;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class PostDtos {

    private PostDtos() {}

    /**
     * {@code authorName} is only read for guests; members post under their display name.
     * {@code playerId} tags a moment with a player (moments only). Lengths are checked
     * again, per kind, in MatchPostService.
     */
    public record NewPost(
            @Size(max = 1000, message = "Too long") String body,
            @Size(max = 60, message = "Name must be 60 characters or fewer") String authorName,
            Integer playerId) {}

    /** Public view of a post. Never carries the edit-token hash or the author's user id. */
    public record PostView(Long id, String authorName, boolean guest, String body, Player player,
                           LocalDateTime createdAt, boolean mine) {
        public static PostView of(MatchPost p, boolean mine) {
            return new PostView(p.getId(), p.getAuthorName(), p.isGuest(), p.getBody(), p.getPlayer(),
                    p.getCreatedAt(), mine);
        }
    }

    /** Returned once, on creation. {@code editToken} is set only for guest posts. */
    public record CreatedPost(PostView post, String editToken) {}
}
