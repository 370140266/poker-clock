package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class IcmResultVO {

    private Long totalPrizeCents;
    private List<Row> rows = new ArrayList<Row>();

    @Data
    public static class Row {
        private String name;
        private Long stack;
        private Double chipSharePct;
        private Long icmCents;
        private Long chipChopCents;
        private Double icmPct;
    }
}
