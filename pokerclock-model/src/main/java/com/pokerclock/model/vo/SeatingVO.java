package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SeatingVO {

    private Integer tableCount;
    private Integer seatsPerTable;
    private List<SeatTableVO> tables = new ArrayList<SeatTableVO>();
    private List<SeatVO> unassigned = new ArrayList<SeatVO>();
}
