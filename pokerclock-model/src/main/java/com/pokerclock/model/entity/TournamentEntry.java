package com.pokerclock.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("tournament_entry")
public class TournamentEntry {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long tournamentId;

    private Long playerId;

    private String nameSnapshot;

    /** ACTIVE / ELIMINATED / REENTERED */
    private String status;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Integer tableNo;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Integer seatNo;

    private Integer chips;

    private Long bountyCents;

    private Integer rebuyCount;

    private Integer addonCount;

    private Integer entryNo;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Integer finishRank;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Long eliminatedAt;

    @TableField(fill = FieldFill.INSERT)
    private Long createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedAt;
}
