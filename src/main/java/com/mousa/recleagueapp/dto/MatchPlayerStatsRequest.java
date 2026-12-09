package com.mousa.recleagueapp.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** One player's line for one match. Bounds are generous; they only stop garbage and typos. */
public class MatchPlayerStatsRequest {
    private Integer playerId;
    private Long matchId;
    @Size(max = 100, message = "Team name must be 100 characters or fewer")
    private String teamName;
    @Min(value = 0, message = "Runs can't be negative") @Max(value = 500, message = "Runs look too high")
    private Integer runs;
    @Min(value = 0, message = "Runs conceded can't be negative") @Max(value = 500, message = "Runs conceded look too high")
    private Integer runsConceded;
    @Min(value = 0, message = "Wickets can't be negative") @Max(value = 30, message = "Wickets look too high")
    private Integer wickets;
    @DecimalMin(value = "0.0", message = "Overs can't be negative") @DecimalMax(value = "50.0", message = "Overs look too high")
    private Double oversBowled;
    @Min(value = -100, message = "Points look too low") @Max(value = 1000, message = "Points look too high")
    private Integer contributions;

    public Integer getPlayerId() { return playerId; }
    public void setPlayerId(Integer playerId) { this.playerId = playerId; }

    public Long getMatchId() { return matchId; }
    public void setMatchId(Long matchId) { this.matchId = matchId; }

    public String getTeamName() { return teamName; }
    public void setTeamName(String teamName) { this.teamName = teamName; }

    public Integer getRuns() { return runs; }
    public void setRuns(Integer runs) { this.runs = runs; }

    public Integer getRunsConceded() { return runsConceded; }
    public void setRunsConceded(Integer runsConceded) { this.runsConceded = runsConceded; }

    public Integer getWickets() { return wickets; }
    public void setWickets(Integer wickets) { this.wickets = wickets; }

    public Double getOversBowled() { return oversBowled; }
    public void setOversBowled(Double oversBowled) { this.oversBowled = oversBowled; }

    public Integer getContributions() { return contributions; }
    public void setContributions(Integer contributions) { this.contributions = contributions; }
}
