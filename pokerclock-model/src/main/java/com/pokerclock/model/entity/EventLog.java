package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("event_log")
public class EventLog {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long tournamentId;

    private String type;

    private String message;

    @TableField(fill = FieldFill.INSERT)
    private Long createdAt;
}
