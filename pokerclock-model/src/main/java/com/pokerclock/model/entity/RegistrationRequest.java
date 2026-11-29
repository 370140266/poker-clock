package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("registration_request")
public class RegistrationRequest {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long tournamentId;

    private String name;

    private String phone;

    private String note;

    /** PENDING / APPROVED / REJECTED */
    private String status;

    private Long entryId;

    private String decisionNote;

    @TableField(fill = FieldFill.INSERT)
    private Long createdAt;

    private Long decidedAt;
}
