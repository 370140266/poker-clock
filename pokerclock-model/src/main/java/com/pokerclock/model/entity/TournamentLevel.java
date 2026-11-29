package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("tournament_level")
public class TournamentLevel {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long tournamentId;

    private Integer levelOrder;

    private Boolean isBreak;

    private Integer smallBlind;

    private Integer bigBlind;

    private Integer ante;

    private Integer durationSeconds;

    private String label;
}
