package com.mousa.recleagueapp.service;

import com.mousa.recleagueapp.dto.PostDtos.CreatedPost;
import com.mousa.recleagueapp.dto.PostDtos.PostView;
import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.model.LeagueMember;
import com.mousa.recleagueapp.model.MatchPost;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.model.PostKind;
import com.mousa.recleagueapp.repository.MatchPostRepository;
import com.mousa.recleagueapp.repository.MatchRepository;
import com.mousa.recleagueapp.repository.PlayerRepository;
import com.mousa.recleagueapp.security.SignupTokens;
import com.mousa.recleagueapp.util.PlainText;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Comments and memorable moments on a match.
 *
 * Who posts as what is decided here, not by the client: a league member posts under their
 * display name; anyone else (logged out, or logged in without joining) is a guest who must
 * give a name, and only when {@code app.guests.enabled}. A guest gets a one-time edit token
 * to delete their own post later; only its hash is stored.
 */
@Service
public class MatchPostService {

    /** Bounds what one match can accumulate if someone gets past the rate limit. */
    public static final int MAX_POSTS_PER_MATCH = 500;

    /** Who is asking. {@code userId} is the Supabase sub, or null when logged out. */
    public record Viewer(String userId, boolean member, boolean organizer) {
        public static final Viewer ANONYMOUS = new Viewer(null, false, false);
    }

    private final MatchPostRepository posts;
    private final MatchRepository matches;
    private final PlayerRepository players;
    private final LeagueService league;
    private final AuditService audit;
    private final Clock clock;
    private final boolean guestsEnabled;

    public MatchPostService(MatchPostRepository posts, MatchRepository matches, PlayerRepository players,
                            LeagueService league, AuditService audit, Clock clock,
                            @Value("${app.guests.enabled:${GUESTS_ENABLED:true}}") boolean guestsEnabled) {
        this.posts = posts;
        this.matches = matches;
        this.players = players;
        this.league = league;
        this.audit = audit;
        this.clock = clock;
        this.guestsEnabled = guestsEnabled;
    }

    public boolean guestsEnabled() {
        return guestsEnabled;
    }

    @Transactional(readOnly = true)
    public List<PostView> list(Long matchId, PostKind kind, Viewer viewer) {
        requireMatch(matchId);
        return posts.findByMatchIdAndKindOrderByCreatedAtAscIdAsc(matchId, kind).stream()
                .map(p -> PostView.of(p, isAuthor(p, viewer)))
                .toList();
    }

    @Transactional
    public CreatedPost create(Long matchId, PostKind kind, String body, String guestName, Integer playerId,
                              Viewer viewer) {
        requireMatch(matchId);
        String text = PlainText.block(body, kind.maxLength(), kind == PostKind.MOMENT ? "Moment" : "Comment");

        Player player = null;
        if (playerId != null) {
            if (kind != PostKind.MOMENT) throw ApiException.badRequest("Only moments can be tagged with a player");
            player = players.findById(playerId).orElseThrow(() -> ApiException.badRequest("Unknown player"));
        }

        if (posts.countByMatchId(matchId) >= MAX_POSTS_PER_MATCH) {
            throw ApiException.conflict("This match has had its say: no more posts can be added.");
        }

        Optional<LeagueMember> member = viewer.member() ? league.membership(viewer.userId()) : Optional.empty();
        LocalDateTime now = LocalDateTime.now(clock);
        if (member.isPresent()) {
            MatchPost saved = posts.save(new MatchPost(matchId, kind, text, player, viewer.userId(),
                    member.get().getDisplayName(), false, null, now));
            return new CreatedPost(PostView.of(saved, true), null);
        }

        if (!guestsEnabled) {
            throw ApiException.forbidden("Log in as a league member to post.");
        }
        String name = PlainText.line(guestName, LeagueService.DISPLAY_NAME_MAX, "Name");
        String token = SignupTokens.newToken();
        MatchPost saved = posts.save(new MatchPost(matchId, kind, text, player, null, name, true,
                SignupTokens.hash(token), now));
        return new CreatedPost(PostView.of(saved, true), token);
    }

    /** The author (same account, or a guest with their edit token) or an organiser. */
    @Transactional
    public void delete(Long matchId, PostKind kind, Long postId, String editToken, Viewer viewer) {
        MatchPost post = posts.findByIdAndMatchIdAndKind(postId, matchId, kind)
                .orElseThrow(() -> ApiException.notFound("That post isn't here"));
        boolean author = isAuthor(post, viewer) || (post.isGuest() && SignupTokens.matches(editToken, post.getEditTokenHash()));
        if (!author && !viewer.organizer()) {
            throw ApiException.forbidden("Only whoever posted this, or an organiser, can remove it");
        }
        posts.delete(post);
        if (!author) {
            audit.record(AuditEventType.POST_DELETED, matchId, null, AuditService.currentActor(),
                    kind.name().toLowerCase() + "=" + postId);
        }
    }

    private static boolean isAuthor(MatchPost p, Viewer viewer) {
        return p.getAuthorUserId() != null && viewer.userId() != null && p.getAuthorUserId().equals(viewer.userId());
    }

    private void requireMatch(Long matchId) {
        if (!matches.existsById(matchId)) throw ApiException.notFound("Match not found");
    }
}
