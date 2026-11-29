package com.pokerclock.model.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class LoginRequest {

    @NotBlank(message = "请输入管理员口令")
    private String password;
}
