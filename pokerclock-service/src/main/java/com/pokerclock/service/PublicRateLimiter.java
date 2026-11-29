package com.pokerclock.service;

import com.pokerclock.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量级匿名接口限流，按“来源 IP + 业务 key”限制时间窗口内的请求次数。
 * 仅用于单机部署，重启后计数清空。
 */
@Component
public class PublicRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10000;

    private final ConcurrentHashMap<String, Deque<Long>> windows =
            new ConcurrentHashMap<String, Deque<Long>>();

    public void check(String key, int maxRequests, long windowMs) {
        long now = System.currentTimeMillis();
        Deque<Long> hits = windows.get(key);
        if (hits == null) {
            Deque<Long> created = new ArrayDeque<Long>();
            hits = windows.putIfAbsent(key, created);
            if (hits == null) {
                hits = created;
            }
        }
        synchronized (hits) {
            long cutoff = now - windowMs;
            while (!hits.isEmpty() && hits.peekFirst() < cutoff) {
                hits.pollFirst();
            }
            if (hits.size() >= maxRequests) {
                throw new BizException(429, "操作过于频繁，请稍后再试");
            }
            hits.addLast(now);
        }
        if (windows.size() > MAX_TRACKED_KEYS) {
            evictExpired(now - windowMs);
        }
    }

    private void evictExpired(long cutoff) {
        Iterator<Map.Entry<String, Deque<Long>>> iterator = windows.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Deque<Long>> entry = iterator.next();
            Deque<Long> hits = entry.getValue();
            synchronized (hits) {
                while (!hits.isEmpty() && hits.peekFirst() < cutoff) {
                    hits.pollFirst();
                }
                if (hits.isEmpty()) {
                    iterator.remove();
                }
            }
        }
    }
}
