package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class PointTransactionVO {

    private Long id;
    private Long userId;
    private Long delta;
    private Long balanceAfter;
    private String reason;
    private Long createdAt;
}
