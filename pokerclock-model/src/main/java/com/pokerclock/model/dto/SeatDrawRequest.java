package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.Min;

@Data
public class SeatDrawRequest {

    @Min(value = 1, message = "至少 1 桌")
    private Integer tableCount;

    @Min(value = 2, message = "每桌至少 2 个座位")
    private Integer seatsPerTable;
}
