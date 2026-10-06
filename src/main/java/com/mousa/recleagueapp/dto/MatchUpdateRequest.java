package com.mousa.recleagueapp.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Partial update for a match. Null fields are left alone. A separate type from the entity
 * so defaults on the entity (like capacity) can't silently overwrite stored values.
 */
public record MatchUpdateRequest(
        @Size(max = 100) String teamA,
        @Size(max = 100) String teamB,
        @Size(max = 200) String result,
        Long momId,
        @Size(max = 200) String location,
        Integer pitch,
        LocalDateTime startTime,
        @Min(value = 2, message = "A match needs at least 2 spots")
        @Max(value = 50, message = "A match can have at most 50 spots")
        Integer capacity) {}
