package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class PlayerVO {

    private Long id;
    private String name;
    private String phone;
    private String note;
    private Long createdAt;

    private Integer games;
    private Integer entries;
    private Integer wins;
    private Integer cashes;
    private Long totalWinningsCents;
    private Long totalCostCents;
    private Long netCents;
    private Integer points;
}
