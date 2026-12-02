package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.PlayerRequest;
import com.mousa.recleagueapp.model.Player;
import com.mousa.recleagueapp.repository.PlayerRepository;
import com.mousa.recleagueapp.service.PlayerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Reading the roster is public; changing it is organiser-only (SecurityConfig's default rule). */
@RestController
public class PlayerController {
    private final PlayerRepository playerRepository;
    private final PlayerService players;

    public PlayerController(PlayerRepository playerRepository, PlayerService players) {
        this.playerRepository = playerRepository;
        this.players = players;
    }

    @GetMapping("/players")
    public List<Player> getAllPlayers() {
        return playerRepository.findAll();
    }

    @PostMapping("/players")
    public Player createPlayer(@Valid @RequestBody PlayerRequest body) {
        return players.create(body.name());
    }

    @PatchMapping("/players/{id}")
    public Player renamePlayer(@PathVariable Integer id, @Valid @RequestBody PlayerRequest body) {
        return players.rename(id, body.name());
    }

    /** 409 if the player has stats or a man-of-the-match award; otherwise removes them. */
    @DeleteMapping("/players/{id}")
    public ResponseEntity<Void> deletePlayer(@PathVariable Integer id) {
        players.delete(id);
        return ResponseEntity.noContent().build();
    }
}
