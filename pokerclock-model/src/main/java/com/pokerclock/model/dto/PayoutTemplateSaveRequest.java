package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import java.util.List;

@Data
public class PayoutTemplateSaveRequest {

    @NotBlank(message = "模板名称不能为空")
    private String name;

    private String description;

    @Valid
    @NotEmpty(message = "至少需要一条奖励配置")
    private List<PayoutItemDto> items;
}
