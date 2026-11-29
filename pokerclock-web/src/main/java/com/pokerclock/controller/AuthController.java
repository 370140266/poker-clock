package com.pokerclock.controller;

import com.pokerclock.auth.AdminAuthInterceptor;
import com.pokerclock.auth.TokenStore;
import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.LoginRequest;
import com.pokerclock.model.vo.AuthResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final TokenStore tokenStore;

    public AuthController(TokenStore tokenStore) {
        this.tokenStore = tokenStore;
    }

    @PostMapping("/login")
    public R<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        return R.ok(tokenStore.login(request.getPassword(), clientKey(servletRequest)));
    }

    @PostMapping("/logout")
    public R<Void> logout(@RequestHeader(value = AdminAuthInterceptor.TOKEN_HEADER, required = false) String token) {
        tokenStore.logout(token);
        return R.ok();
    }

    @GetMapping("/check")
    public R<Boolean> check() {
        return R.ok(Boolean.TRUE);
    }

    private String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.trim().isEmpty()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
