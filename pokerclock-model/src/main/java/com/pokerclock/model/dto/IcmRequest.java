package com.pokerclock.model.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class IcmRequest {

    private List<String> names = new ArrayList<String>();

    private List<Long> stacks = new ArrayList<Long>();

    /** 按名次从第 1 名开始的奖金（分） */
    private List<Long> payouts = new ArrayList<Long>();
}
