package com.mousa.recleagueapp.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Saves a whole reviewed scorecard in one go. */
public class BulkStatsRequest {
    private Long matchId;
    @Valid
    @Size(max = 60, message = "A scorecard can't have more than 60 rows")
    private List<MatchPlayerStatsRequest> rows;
    /** Replace any stats already recorded for this match instead of adding to them. */
    private boolean replaceExisting;

    public Long getMatchId() { return matchId; }
    public void setMatchId(Long matchId) { this.matchId = matchId; }

    public List<MatchPlayerStatsRequest> getRows() { return rows; }
    public void setRows(List<MatchPlayerStatsRequest> rows) { this.rows = rows; }

    public boolean isReplaceExisting() { return replaceExisting; }
    public void setReplaceExisting(boolean replaceExisting) { this.replaceExisting = replaceExisting; }
}
