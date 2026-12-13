package com.mousa.recleagueapp.dto;

import com.mousa.recleagueapp.model.LeagueMember;
import com.mousa.recleagueapp.model.LeagueRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Request and response bodies for /league. Entities are never bound or returned directly. */
public final class LeagueDtos {

    private LeagueDtos() {}

    /** Public: never includes the invite code. */
    public record LeagueInfo(String name, boolean guestsEnabled) {}

    public record JoinRequest(
            @NotBlank(message = "Invite code is required")
            @Size(max = 64, message = "That invite code isn't right")
            String code,

            @NotBlank(message = "Display name is required")
            @Size(max = 60, message = "Display name must be 60 characters or fewer")
            String displayName) {}

    /** What a member sees about themselves after joining. */
    public record Membership(String displayName, LeagueRole role, LocalDateTime joinedAt) {
        public static Membership of(LeagueMember m) {
            return new Membership(m.getDisplayName(), m.getRole(), m.getJoinedAt());
        }
    }

    /** Organisers only: includes email, never the Supabase user id. */
    public record MemberView(Long id, String displayName, String email, LeagueRole role, LocalDateTime joinedAt) {
        public static MemberView of(LeagueMember m) {
            return new MemberView(m.getId(), m.getDisplayName(), m.getEmail(), m.getRole(), m.getJoinedAt());
        }
    }

    public record RoleChange(@NotNull(message = "Role must be MEMBER or ADMIN") LeagueRole role) {}

    public record Invite(String code) {}
}
