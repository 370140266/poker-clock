package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class PlayerHistoryRowVO {

    private Long tournamentId;
    private String tournamentName;
    private Long endTime;
    private Integer entries;
    private Integer bestRank;
    private Long prizeCents;
    private Long bountyCents;
    private Long chargeCents;
    private Long netCents;
    private Integer points;
}
