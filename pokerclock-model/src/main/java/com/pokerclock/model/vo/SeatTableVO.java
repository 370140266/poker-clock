package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SeatTableVO {

    private Integer tableNo;
    private Integer capacity;
    private List<SeatVO> seats = new ArrayList<SeatVO>();
}
