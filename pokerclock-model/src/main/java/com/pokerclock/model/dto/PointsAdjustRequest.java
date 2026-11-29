package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class PointsAdjustRequest {

    /** 正数为增加，负数为扣减；不能为 0。 */
    @NotNull(message = "请输入积分变动值")
    private Long delta;

    @NotBlank(message = "请填写积分变动原因")
    @Size(max = 120, message = "原因最多 120 个字符")
    private String reason;
}
