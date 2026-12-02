package com.mousa.recleagueapp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for creating or renaming a player. Never bind the Player entity from a request. */
public record PlayerRequest(
        @NotBlank(message = "Player name must not be blank")
        @Size(max = 100, message = "Player name must be 100 characters or fewer")
        String name) {}
