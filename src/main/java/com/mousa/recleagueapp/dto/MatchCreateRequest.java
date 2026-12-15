package com.mousa.recleagueapp.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Body for creating a match. The entity is never bound from a request. */
public record MatchCreateRequest(
        @NotNull(message = "Start time is required") LocalDateTime startTime,
        @Size(max = 200, message = "Location must be 200 characters or fewer") String location,
        @Min(value = 0, message = "Pitch can't be negative") @Max(value = 99, message = "Pitch number looks wrong") Integer pitch,
        @Size(max = 100, message = "Team names must be 100 characters or fewer") String teamA,
        @Size(max = 100, message = "Team names must be 100 characters or fewer") String teamB,
        @Size(max = 200, message = "Result must be 200 characters or fewer") String result,
        Long momId,
        @Min(value = 2, message = "A match needs at least 2 spots")
        @Max(value = 50, message = "A match can have at most 50 spots")
        Integer capacity) {}
