package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class OddsResultVO {

    private Integer iterations;
    private Long elapsedMs;
    private Boolean approximate;
    private List<PlayerEquity> players = new ArrayList<PlayerEquity>();

    @Data
    public static class PlayerEquity {
        private String name;
        private List<String> cards;
        private Double winPct;
        private Double tiePct;
        private Double equityPct;
    }
}
