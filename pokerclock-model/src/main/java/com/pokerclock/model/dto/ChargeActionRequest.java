package com.pokerclock.model.dto;

import lombok.Data;

@Data
public class ChargeActionRequest {

    private Boolean paid = Boolean.TRUE;

    /** 可选，默认使用赛事配置的买入/Add-on 金额 */
    private Long amountCents;

    private String note;
}
