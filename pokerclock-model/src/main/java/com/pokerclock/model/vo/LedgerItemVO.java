package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class LedgerItemVO {

    private Long id;
    private String direction;
    private String category;
    private Long entryId;
    private Integer entryNo;
    private Long playerId;
    private String playerName;
    private Long amountCents;
    private Boolean paid;
    private Boolean cancelled;
    private Long refId;
    private String note;
    private Long createdAt;
}
