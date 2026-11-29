package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

@Data
public class LedgerCreateRequest {

    private Long entryId;

    private Long playerId;

    /** FEE / FOOD / REFUND / OTHER_CHARGE */
    @NotBlank(message = "请选择记账类型")
    private String category;

    @NotNull(message = "金额不能为空")
    @Min(value = 1, message = "金额必须大于 0")
    private Long amountCents;

    private Boolean paid = Boolean.TRUE;

    private String note;
}
