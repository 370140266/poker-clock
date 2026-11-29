package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class EntryVO {

    private Long id;
    private Long tournamentId;
    private Long playerId;
    private String playerName;
    private String status;
    private Integer tableNo;
    private Integer seatNo;
    private Integer chips;
    private Long bountyCents;
    private Integer rebuyCount;
    private Integer addonCount;
    private Integer entryNo;
    private Integer finishRank;
    private Long eliminatedAt;
    private Long createdAt;

    private Long totalChargeCents;
    private Long paidChargeCents;
    private Long outstandingChargeCents;
    private Long awardCents;
    private Long refundCents;
    private Long netCents;
}
