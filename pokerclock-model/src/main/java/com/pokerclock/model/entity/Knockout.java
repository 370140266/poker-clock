package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("knockout")
public class Knockout {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long tournamentId;

    private Long eliminatedEntryId;

    private Long eliminatorEntryId;

    /** STANDARD / PROGRESSIVE */
    private String bountyType;

    private Long immediateCents;

    private Long carriedCents;

    @TableField(fill = FieldFill.INSERT)
    private Long createdAt;
}
