package com.mousa.recleagueapp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mousa.recleagueapp.model.AppUser;
import com.mousa.recleagueapp.model.Role;
import com.mousa.recleagueapp.repository.AppUserRepository;
import com.mousa.recleagueapp.support.PostgresTestcontainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@Testcontainers(disabledWithoutDocker = true)
class AuthControllerTest {

    static final String PASSWORD = "correct horse battery";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        users.deleteAll();
        users.save(new AppUser("mousa", encoder.encode(PASSWORD), Role.ORGANIZER, LocalDateTime.now()));
    }

    @Test
    void loginIssuesATokenThatUnlocksOrganizerEndpoints() throws Exception {
        String token = login("mousa", PASSWORD);

        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("mousa"))
                .andExpect(jsonPath("$.role").value("ORGANIZER"));
        mvc.perform(post("/players").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"New\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void usernameIsCaseInsensitive() throws Exception {
        assertThat(login("MOUSA", PASSWORD)).isNotBlank();
    }

    @Test
    void wrongPasswordAndUnknownUserGetTheSameAnswer() throws Exception {
        mvc.perform(loginRequest("mousa", "nope nope nope"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Wrong username or password"));
        mvc.perform(loginRequest("nobody", PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Wrong username or password"));
    }

    @Test
    void passwordsAreStoredAsBcrypt() {
        String hash = users.findByUsernameIgnoreCase("mousa").orElseThrow().getPasswordHash();
        assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);
    }

    @Test
    void organizersCanAddOrganizers() throws Exception {
        String token = login("mousa", PASSWORD);
        String body = "{\"username\":\"helper\",\"password\":\"another long password\"}";

        mvc.perform(post("/auth/organizers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/organizers").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/auth/organizers").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        mvc.perform(post("/auth/organizers").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"x y\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest());

        assertThat(login("helper", "another long password")).isNotBlank();
    }

    @Test
    void changingPasswordRequiresTheCurrentOne() throws Exception {
        String token = login("mousa", PASSWORD);
        mvc.perform(put("/auth/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong\",\"newPassword\":\"a brand new password\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/auth/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"a brand new password\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(loginRequest("mousa", PASSWORD)).andExpect(status().isUnauthorized());
        assertThat(login("mousa", "a brand new password")).isNotBlank();
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(loginRequest(username, password))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    private org.springframework.test.web.servlet.RequestBuilder loginRequest(String username, String password) {
        return post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
    }
}
