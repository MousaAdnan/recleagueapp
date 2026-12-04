package com.mousa.recleagueapp.security;

import com.mousa.recleagueapp.model.AppUser;
import com.mousa.recleagueapp.model.Role;
import com.mousa.recleagueapp.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Creates the first organizer from ADMIN_USERNAME / ADMIN_PASSWORD on startup, so a fresh
 * deployment can be logged into. Does nothing if that account already exists — it never
 * resets a password — so the variables can stay set (or be removed) after the first boot.
 */
@Component
public class OrganizerBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(OrganizerBootstrap.class);
    static final int MIN_PASSWORD_LENGTH = 10;

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String username;
    private final String password;

    public OrganizerBootstrap(AppUserRepository users,
                              PasswordEncoder passwordEncoder,
                              Clock clock,
                              @Value("${app.bootstrap.organizer.username:}") String username,
                              @Value("${app.bootstrap.organizer.password:}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isEmpty() || password.isEmpty()) {
            if (users.count() == 0) {
                log.warn("No organizer accounts exist. Set ADMIN_USERNAME and ADMIN_PASSWORD to create one.");
            }
            return;
        }
        if (users.existsByUsernameIgnoreCase(username)) {
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        users.save(new AppUser(username, passwordEncoder.encode(password), Role.ORGANIZER, LocalDateTime.now(clock)));
        log.info("Created organizer account '{}'", username);
    }
}
