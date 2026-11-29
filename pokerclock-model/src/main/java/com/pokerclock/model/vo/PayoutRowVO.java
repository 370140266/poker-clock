package com.pokerclock.model.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PayoutRowVO {

    private Integer rank;
    private BigDecimal percentage;
    private Long amountCents;
    private Long entryId;
    private String playerName;
}
