package com.pokerclock.model.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SidePotRequest {

    private List<SidePotPlayer> players = new ArrayList<SidePotPlayer>();

    @Data
    public static class SidePotPlayer {
        private String name;
        private Long contribution = 0L;
        private Boolean folded = Boolean.FALSE;
    }
}
