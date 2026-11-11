package com.mousa.recleagueapp.dto;

import com.mousa.recleagueapp.model.Player;

import java.util.List;

/** A match's published teams, in listed order. Both lists are empty when none are published. */
public record TeamSheet(List<Player> teamA, List<Player> teamB) {
    public boolean isEmpty() { return teamA.isEmpty() && teamB.isEmpty(); }
}
