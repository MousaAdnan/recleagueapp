package com.mousa.recleagueapp.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Player ids for each side, in the order they should be listed. */
public record TeamSheetRequest(
        @NotNull(message = "teamA is required")
        @Size(min = 1, max = 30, message = "Each team needs between 1 and 30 players")
        List<@NotNull(message = "Player ids can't be empty") Integer> teamA,

        @NotNull(message = "teamB is required")
        @Size(min = 1, max = 30, message = "Each team needs between 1 and 30 players")
        List<@NotNull(message = "Player ids can't be empty") Integer> teamB) {
}
