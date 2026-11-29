package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

@Data
public class SeatMoveRequest {

    @NotNull
    @Min(1)
    private Integer tableNo;

    @NotNull
    @Min(1)
    private Integer seatNo;
}
