package com.pokerclock.auth;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.vo.AuthResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 简易管理员令牌：登录成功后发放内存 UUID，默认 8 小时有效。
 * 只适用于单实例部署，重启后需要重新登录。
 */
@Component
public class TokenStore {

    private static final int MAX_FAILURES = 5;
    private static final long FAILURE_WINDOW_MS = 60_000L;

    private final String password;
    private final long ttlMillis;

    private final Map<String, Long> tokens = new ConcurrentHashMap<String, Long>();
    private final Map<String, Deque<Long>> failures = new ConcurrentHashMap<String, Deque<Long>>();

    public TokenStore(@Value("${pokerclock.admin-password:poker123}") String password,
                      @Value("${pokerclock.token-ttl-hours:8}") long ttlHours) {
        this.password = password == null ? "" : password;
        this.ttlMillis = Math.max(1L, ttlHours) * 3600_000L;
    }

    public AuthResponse login(String rawPassword, String clientKey) {
        long now = System.currentTimeMillis();
        String key = clientKey == null || clientKey.trim().isEmpty() ? "unknown" : clientKey;
        Deque<Long> attempts = failures.computeIfAbsent(key, k -> new ArrayDeque<Long>());
        synchronized (attempts) {
            prune(attempts, now);
            if (attempts.size() >= MAX_FAILURES) {
                throw new BizException(429, "口令错误次数过多，请 1 分钟后再试");
            }
        }
        if (!matches(rawPassword)) {
            synchronized (attempts) {
                attempts.addLast(now);
            }
            throw new BizException(401, "管理员口令错误");
        }
        failures.remove(key);
        cleanup(now);
        String token = UUID.randomUUID().toString().replace("-", "");
        long expiresAt = now + ttlMillis;
        tokens.put(token, expiresAt);
        AuthResponse response = new AuthResponse();
        response.setToken(token);
        response.setExpiresAt(expiresAt);
        response.setExpiresInSeconds(ttlMillis / 1000L);
        return response;
    }

    public boolean isValid(String token) {
        if (token == null || token.trim().isEmpty()) {
            return false;
        }
        Long expiresAt = tokens.get(token);
        if (expiresAt == null) {
            return false;
        }
        if (expiresAt <= System.currentTimeMillis()) {
            tokens.remove(token);
            return false;
        }
        return true;
    }

    public void logout(String token) {
        if (token != null) {
            tokens.remove(token);
        }
    }

    private boolean matches(String rawPassword) {
        byte[] actual = (rawPassword == null ? "" : rawPassword).getBytes(StandardCharsets.UTF_8);
        byte[] expected = password.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(actual, expected);
    }

    private void prune(Deque<Long> attempts, long now) {
        while (!attempts.isEmpty() && attempts.peekFirst() <= now - FAILURE_WINDOW_MS) {
            attempts.pollFirst();
        }
    }

    private void cleanup(long now) {
        for (Map.Entry<String, Long> entry : tokens.entrySet()) {
            if (entry.getValue() <= now) {
                tokens.remove(entry.getKey());
            }
        }
    }
}
