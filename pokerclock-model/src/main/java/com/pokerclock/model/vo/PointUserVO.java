package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class PointUserVO {

    private Long id;
    private String name;
    private String phone;
    private String note;
    private String publicToken;
    private Long balance;
    private Boolean active;
    private Long createdAt;
    private Long updatedAt;
    private Long transactionCount;
}
