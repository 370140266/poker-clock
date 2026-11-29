package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class LevelVO {

    private Long id;
    private Integer levelOrder;
    private Boolean isBreak;
    private Integer smallBlind;
    private Integer bigBlind;
    private Integer ante;
    private Integer durationSeconds;
    private String label;
}
