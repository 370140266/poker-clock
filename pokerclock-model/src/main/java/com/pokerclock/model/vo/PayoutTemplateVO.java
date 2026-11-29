package com.pokerclock.model.vo;

import com.pokerclock.model.entity.PayoutTemplate;
import com.pokerclock.model.entity.PayoutTemplateItem;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class PayoutTemplateVO {

    private PayoutTemplate template;
    private List<PayoutTemplateItem> items = new ArrayList<PayoutTemplateItem>();
}
