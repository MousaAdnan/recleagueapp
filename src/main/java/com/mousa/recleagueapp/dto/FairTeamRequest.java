package com.mousa.recleagueapp.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public class FairTeamRequest {
    @Size(max = 60, message = "At most 60 players can be balanced at once")
    private List<@NotNull(message = "Player ids can't be empty") Integer> playerIds;

    public List<Integer> getPlayerIds() { return playerIds; }
    public void setPlayerIds(List<Integer> playerIds) { this.playerIds = playerIds; }
}
