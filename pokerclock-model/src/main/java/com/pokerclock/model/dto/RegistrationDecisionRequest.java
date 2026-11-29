package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.Size;

@Data
public class RegistrationDecisionRequest {

    /** 审核通过时是否已收报名费；自助报名默认按未收处理。 */
    private Boolean paid = Boolean.FALSE;

    @Size(max = 200, message = "备注最多 200 个字符")
    private String note;
}
