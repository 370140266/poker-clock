package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class PublicPointsVO {

    private String name;
    private Long balance;
    private Long createdAt;
    private List<PointTransactionVO> transactions = new ArrayList<PointTransactionVO>();
}
