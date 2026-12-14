package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.PostDtos.CreatedPost;
import com.mousa.recleagueapp.dto.PostDtos.NewPost;
import com.mousa.recleagueapp.dto.PostDtos.PostView;
import com.mousa.recleagueapp.model.PostKind;
import com.mousa.recleagueapp.security.LeagueAuthenticationConverter;
import com.mousa.recleagueapp.service.MatchPostService;
import com.mousa.recleagueapp.service.MatchPostService.Viewer;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Locale;

/**
 * Comments and memorable moments: {@code /matches/{id}/comments} and
 * {@code /matches/{id}/moments}. Reading is public. Posting and deleting are open to anyone
 * at the HTTP layer (SecurityConfig); MatchPostService decides member vs guest and who may
 * delete what.
 */
@RestController
@RequestMapping("/matches/{matchId}/{kind:comments|moments}")
public class MatchPostController {

    private final MatchPostService posts;

    public MatchPostController(MatchPostService posts) {
        this.posts = posts;
    }

    @GetMapping
    public List<PostView> list(@PathVariable Long matchId, @PathVariable String kind, Authentication auth) {
        return posts.list(matchId, kindOf(kind), viewer(auth));
    }

    @PostMapping
    public ResponseEntity<CreatedPost> create(@PathVariable Long matchId, @PathVariable String kind,
                                              @Valid @RequestBody NewPost body, Authentication auth) {
        CreatedPost created = posts.create(matchId, kindOf(kind), body.body(), body.authorName(), body.playerId(),
                viewer(auth));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** Guests send the edit token from their post in {@code X-Post-Token}. */
    @DeleteMapping("/{postId}")
    public ResponseEntity<Void> delete(@PathVariable Long matchId, @PathVariable String kind, @PathVariable Long postId,
                                       @RequestHeader(value = "X-Post-Token", required = false) String token,
                                       Authentication auth) {
        posts.delete(matchId, kindOf(kind), postId, token, viewer(auth));
        return ResponseEntity.noContent().build();
    }

    private static PostKind kindOf(String path) {
        return PostKind.valueOf(path.substring(0, path.length() - 1).toUpperCase(Locale.ROOT));
    }

    static Viewer viewer(Authentication auth) {
        if (!(auth instanceof JwtAuthenticationToken jwt)) return Viewer.ANONYMOUS;
        List<String> roles = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        return new Viewer(jwt.getToken().getSubject(),
                roles.contains(LeagueAuthenticationConverter.ROLE_MEMBER),
                roles.contains(LeagueAuthenticationConverter.ROLE_ORGANIZER));
    }
}
