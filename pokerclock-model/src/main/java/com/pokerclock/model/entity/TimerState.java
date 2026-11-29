package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("timer_state")
public class TimerState {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long tournamentId;

    /** IDLE / RUNNING / PAUSED / OVERTIME / FINISHED */
    private String status;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Long currentLevelId;

    private Long elapsedMs;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Long startedAt;

    private Boolean autoAdvance;

    private Integer version;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedAt;
}
