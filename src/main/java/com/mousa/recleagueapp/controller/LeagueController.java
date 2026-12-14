package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.LeagueDtos.*;
import com.mousa.recleagueapp.service.LeagueService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * The league and its members. {@code GET /league} is public, joining needs a login, and
 * everything else is organiser-only through SecurityConfig's default rule.
 */
@RestController
@RequestMapping("/league")
public class LeagueController {

    private final LeagueService league;
    private final boolean guestsEnabled;

    public LeagueController(LeagueService league, @Value("${app.guests.enabled:${GUESTS_ENABLED:true}}") boolean guestsEnabled) {
        this.league = league;
        this.guestsEnabled = guestsEnabled;
    }

    @GetMapping
    public LeagueInfo info() {
        return new LeagueInfo(league.league().getName(), guestsEnabled);
    }

    @PostMapping("/join")
    public ResponseEntity<Membership> join(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody JoinRequest body) {
        var m = league.join(jwt.getSubject(), jwt.getClaimAsString("email"), body.code(), body.displayName());
        return ResponseEntity.status(HttpStatus.CREATED).body(Membership.of(m));
    }

    @GetMapping("/members")
    public List<MemberView> members() {
        return league.members().stream().map(MemberView::of).toList();
    }

    @PatchMapping("/members/{id}")
    public MemberView changeRole(@PathVariable Long id, @Valid @RequestBody RoleChange body) {
        return MemberView.of(league.changeRole(id, body.role()));
    }

    @DeleteMapping("/members/{id}")
    public ResponseEntity<Void> remove(@PathVariable Long id) {
        league.remove(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/invite")
    public Invite invite() {
        return new Invite(league.inviteCode());
    }

    @PostMapping("/invite/rotate")
    public Invite rotate() {
        return new Invite(league.rotateInviteCode());
    }
}
