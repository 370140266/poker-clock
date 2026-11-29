package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class TransferVO {

    private Long fromPlayerId;
    private String fromPlayerName;
    private Long toPlayerId;
    private String toPlayerName;
    private Long amountCents;
}
