package com.mousa.recleagueapp.security;

import com.mousa.recleagueapp.model.LeagueMember;
import com.mousa.recleagueapp.model.LeagueRole;
import com.mousa.recleagueapp.repository.LeagueMemberRepository;
import com.mousa.recleagueapp.service.LeagueService;
import com.mousa.recleagueapp.support.PostgresTestcontainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/** Roles come from league_members (plus the app_metadata bootstrap), never from email or user_metadata. */
@SpringBootTest
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class LeagueRolesTest {

    @Autowired LeagueAuthenticationConverter converter;
    @Autowired LeagueService league;
    @Autowired LeagueMemberRepository members;

    @BeforeEach
    void clean() {
        members.deleteAll();
    }

    @Test
    void noMembershipMeansSignedInWithoutRoles() {
        assertThat(roles(jwt("stranger", c -> {}))).isEmpty();
    }

    @Test
    void memberRowGivesMember() {
        save("m1", LeagueRole.MEMBER);
        assertThat(roles(jwt("m1", c -> {}))).containsExactly("ROLE_MEMBER");
    }

    @Test
    void adminRowGivesOrganizerAndMember() {
        save("a1", LeagueRole.ADMIN);
        assertThat(roles(jwt("a1", c -> {}))).containsExactlyInAnyOrder("ROLE_ORGANIZER", "ROLE_MEMBER");
    }

    @Test
    void appMetadataBootstrapsAnAdminRow() {
        List<String> r = roles(jwt("boot", c -> c.claim("app_metadata", Map.of("role", "organizer"))));
        assertThat(r).containsExactlyInAnyOrder("ROLE_ORGANIZER", "ROLE_MEMBER");
        LeagueMember row = league.membership("boot").orElseThrow();
        assertThat(row.getRole()).isEqualTo(LeagueRole.ADMIN);
        assertThat(row.getDisplayName()).isEqualTo("captain");

        // Second request doesn't create a duplicate.
        roles(jwt("boot", c -> c.claim("app_metadata", Map.of("role", "organizer"))));
        assertThat(members.count()).isEqualTo(1);
    }

    @Test
    void bootstrapUpgradesAnExistingMemberRow() {
        save("up", LeagueRole.MEMBER);
        roles(jwt("up", c -> c.claim("app_metadata", Map.of("roles", List.of("Organizer")))));
        assertThat(league.membership("up").orElseThrow().getRole()).isEqualTo(LeagueRole.ADMIN);
    }

    @Test
    void userMetadataAndEmailNeverGrantARole() {
        save("a1", LeagueRole.ADMIN);
        // Someone else claiming the admin's email, or writing a role into their own metadata.
        Jwt forged = jwt("attacker", c -> c
                .claim("email", "admin@example.test")
                .claim("user_metadata", Map.of("role", "organizer", "league_role", "ADMIN")));
        assertThat(roles(forged)).isEmpty();
        assertThat(members.count()).isEqualTo(1);
    }

    @Test
    void tokenWithoutSubjectGetsNothing() {
        Jwt noSub = Jwt.withTokenValue("t").header("alg", "none")
                .claim("app_metadata", Map.of("role", "organizer"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        assertThat(roles(noSub)).isEmpty();
    }

    private void save(String sub, LeagueRole role) {
        members.save(new LeagueMember(league.leagueId(), sub, sub + "@example.test", sub, role, LocalDateTime.now()));
    }

    private List<String> roles(Jwt jwt) {
        return converter.authorities(jwt).stream().map(GrantedAuthority::getAuthority).toList();
    }

    private static Jwt jwt(String sub, Consumer<Jwt.Builder> customize) {
        Jwt.Builder b = Jwt.withTokenValue("token").header("alg", "ES256")
                .subject(sub)
                .claim("email", "captain@example.com")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600));
        customize.accept(b);
        return b.build();
    }
}
