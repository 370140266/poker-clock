package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("tournament")
public class Tournament {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String name;

    /** DRAFT / RUNNING / FINISHED / CANCELLED */
    private String status;

    private Long structureId;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Long payoutTemplateId;

    private Long buyInCents;

    private Long feeCents;

    private Long bountyCents;

    private Long addOnCents;

    private Integer addOnChips;

    private Integer startingStack;

    private String currencySymbol;

    private Integer tableCount;

    private Integer seatsPerTable;

    private Integer lateEntryUntilLevel;

    private Integer maxReentries;

    private Integer rebuyUntilLevel;

    private Integer addonUntilLevel;

    private Boolean registrationClosed;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Long startTime;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Long endTime;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String note;

    @TableField(fill = FieldFill.INSERT)
    private Long createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedAt;
}
