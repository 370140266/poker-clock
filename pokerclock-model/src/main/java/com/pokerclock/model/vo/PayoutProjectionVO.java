package com.pokerclock.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class PayoutProjectionVO {

    private Integer entries;
    private Long prizePoolCents;
    private Integer paidPlaces;
    private List<PayoutRowVO> rows = new ArrayList<PayoutRowVO>();
}
