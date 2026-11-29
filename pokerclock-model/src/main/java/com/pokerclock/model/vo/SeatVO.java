package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class SeatVO {

    private Long entryId;
    private Long playerId;
    private String playerName;
    private Integer seatNo;
    private Integer tableNo;
    private Integer chips;
    private Long bountyCents;
    private String status;
}
