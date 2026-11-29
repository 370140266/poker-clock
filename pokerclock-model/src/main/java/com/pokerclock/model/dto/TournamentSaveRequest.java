package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

@Data
public class TournamentSaveRequest {

    @NotBlank(message = "赛事名称不能为空")
    private String name;

    @NotNull(message = "请选择盲注模板")
    private Long structureId;

    private Long payoutTemplateId;

    @NotNull(message = "买入不能为空")
    @Min(value = 0, message = "买入不能为负数")
    private Long buyInCents = 0L;

    @Min(value = 0, message = "服务费不能为负数")
    private Long feeCents = 0L;

    @Min(value = 0, message = "赏金不能为负数")
    private Long bountyCents = 0L;

    @Min(value = 0, message = "Add-on 价格不能为负数")
    private Long addOnCents = 0L;

    @Min(value = 0, message = "Add-on 筹码不能为负数")
    private Integer addOnChips = 0;

    @NotNull(message = "起始筹码不能为空")
    @Min(value = 1, message = "起始筹码至少为 1")
    private Integer startingStack = 10000;

    @Min(value = 1, message = "至少 1 桌")
    private Integer tableCount = 1;

    @Min(value = 2, message = "每桌至少 2 个座位")
    private Integer seatsPerTable = 9;

    @Min(value = 1, message = "迟到报名级别至少为 1")
    private Integer lateEntryUntilLevel = 6;

    @Min(value = 0, message = "最大再报名次数不能为负数")
    private Integer maxReentries = 2;

    @Min(value = 1, message = "重买截止级别至少为 1")
    private Integer rebuyUntilLevel = 8;

    @Min(value = 1, message = "Add-on 截止级别至少为 1")
    private Integer addonUntilLevel = 6;

    private String currencySymbol = "¥";

    private String note;
}
