package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("points_transaction")
public class PointTransaction {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long delta;

    private Long balanceAfter;

    private String reason;

    @TableField(fill = FieldFill.INSERT)
    private Long createdAt;
}
