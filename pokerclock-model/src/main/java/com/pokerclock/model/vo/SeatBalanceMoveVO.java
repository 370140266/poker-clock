package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class SeatBalanceMoveVO {

    private Long entryId;
    private String playerName;
    private Integer fromTable;
    private Integer toTable;
    private Integer toSeat;
}
