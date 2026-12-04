package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.exception.ApiException;
import com.mousa.recleagueapp.model.AppUser;
import com.mousa.recleagueapp.model.Role;
import com.mousa.recleagueapp.repository.AppUserRepository;
import com.mousa.recleagueapp.security.TokenService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/auth")
public class AuthController {

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}

    public record LoginResponse(String token, Instant expiresAt, String username, Role role) {}

    public record Me(String username, Role role) {}

    public record NewOrganizerRequest(
            @NotBlank
            @Size(min = 3, max = 50)
            @Pattern(regexp = "[A-Za-z0-9._-]+", message = "Username can only use letters, numbers, . _ and -")
            String username,
            @NotBlank
            @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters")
            String password) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank
            @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters")
            String newPassword) {}

    /**
     * Compared against when the username doesn't exist, so a wrong username takes as long
     * as a wrong password and response timing doesn't reveal which accounts exist.
     */
    private final String dummyHash;

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;
    private final Clock clock;

    public AuthController(AppUserRepository users, PasswordEncoder passwordEncoder,
                          TokenService tokens, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("not-a-real-password-" + System.nanoTime());
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        AppUser user = users.findByUsernameIgnoreCase(req.username().trim()).orElse(null);
        boolean ok = passwordEncoder.matches(req.password(), user != null ? user.getPasswordHash() : dummyHash);
        if (user == null || !ok) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Wrong username or password");
        }
        TokenService.IssuedToken issued = tokens.issue(user);
        return new LoginResponse(issued.token(), issued.expiresAt(), user.getUsername(), user.getRole());
    }

    @GetMapping("/me")
    public Me me(@AuthenticationPrincipal Jwt jwt) {
        AppUser user = users.findByUsernameIgnoreCase(jwt.getSubject())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
        return new Me(user.getUsername(), user.getRole());
    }

    /** An organizer adds another organizer. */
    @PostMapping("/organizers")
    @ResponseStatus(HttpStatus.CREATED)
    public Me createOrganizer(@Valid @RequestBody NewOrganizerRequest req) {
        if (users.existsByUsernameIgnoreCase(req.username())) {
            throw ApiException.conflict("That username is taken");
        }
        AppUser user = users.save(new AppUser(req.username(), passwordEncoder.encode(req.password()),
                Role.ORGANIZER, LocalDateTime.now(clock)));
        return new Me(user.getUsername(), user.getRole());
    }

    @PutMapping("/password")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest req) {
        AppUser user = users.findByUsernameIgnoreCase(jwt.getSubject())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("Current password is wrong");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        users.save(user);
    }
}
