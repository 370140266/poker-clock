package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class PlayerSaveRequest {

    @NotBlank(message = "玩家名称不能为空")
    private String name;

    private String phone;

    private String note;
}
