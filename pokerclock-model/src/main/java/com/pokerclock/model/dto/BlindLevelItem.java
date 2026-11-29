package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

@Data
public class BlindLevelItem {

    private Boolean isBreak = Boolean.FALSE;

    @Min(value = 0, message = "小盲不能为负数")
    private Integer smallBlind = 0;

    @Min(value = 0, message = "大盲不能为负数")
    private Integer bigBlind = 0;

    @Min(value = 0, message = "Ante 不能为负数")
    private Integer ante = 0;

    @NotNull(message = "级别时长不能为空")
    @Min(value = 1, message = "级别时长至少 1 秒")
    private Integer durationSeconds;

    private String label;
}
