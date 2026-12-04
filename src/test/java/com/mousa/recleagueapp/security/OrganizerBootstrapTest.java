package com.mousa.recleagueapp.security;

import com.mousa.recleagueapp.model.AppUser;
import com.mousa.recleagueapp.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OrganizerBootstrapTest {

    final AppUserRepository users = mock(AppUserRepository.class);
    final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

    @Test
    void createsTheFirstOrganizerWithAHashedPassword() {
        when(users.existsByUsernameIgnoreCase("mousa")).thenReturn(false);
        bootstrap("mousa", "a long enough password").run(null);

        ArgumentCaptor<AppUser> saved = ArgumentCaptor.forClass(AppUser.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("mousa");
        assertThat(encoder.matches("a long enough password", saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void neverResetsAnExistingAccount() {
        when(users.existsByUsernameIgnoreCase("mousa")).thenReturn(true);
        bootstrap("mousa", "a long enough password").run(null);
        verify(users, never()).save(any());
    }

    @Test
    void doesNothingWhenNotConfigured() {
        bootstrap("", "").run(null);
        verify(users, never()).save(any());
    }

    @Test
    void refusesAShortPassword() {
        when(users.existsByUsernameIgnoreCase("mousa")).thenReturn(false);
        assertThatThrownBy(() -> bootstrap("mousa", "short").run(null))
                .isInstanceOf(IllegalStateException.class);
    }

    private OrganizerBootstrap bootstrap(String username, String password) {
        return new OrganizerBootstrap(users, encoder, Clock.systemUTC(), username, password);
    }
}
