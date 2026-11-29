package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("ledger_entry")
public class LedgerEntry {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** CHARGE / AWARD */
    private String direction;

    /** BUY_IN, REENTRY, REBUY, ADD_ON, FEE, BOUNTY, FOOD, PRIZE, BOUNTY_WIN, REFUND */
    private String category;

    private Long tournamentId;

    private Long entryId;

    private Long playerId;

    private Long amountCents;

    private Boolean paid;

    private Boolean cancelled;

    /** 关联来源（如淘汰记录 id） */
    private Long refId;

    private String note;

    @TableField(fill = FieldFill.INSERT)
    private Long createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedAt;
}
