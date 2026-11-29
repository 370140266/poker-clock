package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("payout_template_item")
public class PayoutTemplateItem {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long templateId;

    private Integer playerMin;

    private Integer playerMax;

    private Integer rankNo;

    private BigDecimal percentage;
}
