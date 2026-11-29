package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SidePotResultVO {

    private Long total;
    private List<Pot> pots = new ArrayList<Pot>();
    private List<Returned> returned = new ArrayList<Returned>();

    @Data
    public static class Pot {
        private String label;
        private Long amount;
        private List<String> eligibleNames = new ArrayList<String>();
    }

    @Data
    public static class Returned {
        private String playerName;
        private Long amount;
    }
}
