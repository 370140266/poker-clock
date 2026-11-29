package com.pokerclock.model.vo;

import lombok.Data;

@Data
public class AuthResponse {

    private String token;
    private Long expiresAt;
    private Long expiresInSeconds;
}
