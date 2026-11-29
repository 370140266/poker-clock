package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

@Data
public class PayoutItemDto {

    @NotNull(message = "最少人数不能为空")
    @Min(value = 2, message = "最少人数至少为 2")
    private Integer playerMin;

    @NotNull(message = "最多人数不能为空")
    @Min(value = 2, message = "最多人数至少为 2")
    private Integer playerMax;

    @NotNull(message = "名次不能为空")
    @Min(value = 1, message = "名次至少为 1")
    private Integer rankNo;

    @NotNull(message = "比例不能为空")
    @DecimalMin(value = "0", message = "比例不能为负数")
    @DecimalMax(value = "100", message = "比例不能超过 100")
    private BigDecimal percentage;
}
