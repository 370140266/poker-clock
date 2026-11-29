package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class TournamentSummaryVO {

    private Long id;
    private String name;
    private String status;
    private Long buyInCents;
    private Long feeCents;
    private Long bountyCents;
    private String currencySymbol;
    private Integer entriesTotal;
    private Integer playersActive;
    private Long prizePoolCents;
    private Long bountyPoolCents;
    private String timerStatus;
    private Integer currentLevelOrder;
    private String currentLevelLabel;
    private Long startTime;
    private Long endTime;
    private Long createdAt;
}
