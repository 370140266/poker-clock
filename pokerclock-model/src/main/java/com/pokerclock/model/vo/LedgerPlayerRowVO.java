package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class LedgerPlayerRowVO {

    private Long playerId;
    private String playerName;
    private Integer entries;

    private Long chargesCents;
    private Long chargesPaidCents;
    private Long chargesOutstandingCents;
    private Long awardsCents;
    private Long awardsPaidCents;
    private Long awardsOutstandingCents;
    private Long refundCents;
    private Long netCents;
}
