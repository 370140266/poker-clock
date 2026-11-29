package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class LeaderboardRowVO {

    private Integer rank;
    private Long playerId;
    private String playerName;
    private Integer games;
    private Integer entries;
    private Integer wins;
    private Integer cashes;
    private Long winningsCents;
    private Long costCents;
    private Long netCents;
    private Integer points;
    private Double roiPct;
}
