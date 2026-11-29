package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class StatsOverviewVO {

    private Integer tournamentsFinished;
    private Integer tournamentsRunning;
    private Integer totalEntries;
    private Integer totalPlayers;
    private Long totalPrizePoolCents;
    private Long totalBountyCents;
    private Long totalFeeCents;
    private Long avgDurationMinutes;
    private Long activeTournamentId;
}
