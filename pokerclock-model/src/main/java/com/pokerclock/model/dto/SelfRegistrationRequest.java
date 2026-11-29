package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class SelfRegistrationRequest {

    @NotBlank(message = "请输入姓名")
    @Size(max = 50, message = "姓名最多 50 个字符")
    private String name;

    @NotBlank(message = "请输入联系电话")
    @Size(max = 30, message = "联系电话过长")
    private String phone;

    @Size(max = 200, message = "备注最多 200 个字符")
    private String note;
}
