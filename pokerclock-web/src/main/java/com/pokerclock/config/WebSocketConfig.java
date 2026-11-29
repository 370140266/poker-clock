package com.pokerclock.config;

import com.pokerclock.websocket.ClockWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final ClockWebSocketHandler clockWebSocketHandler;

    public WebSocketConfig(ClockWebSocketHandler clockWebSocketHandler) {
        this.clockWebSocketHandler = clockWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(clockWebSocketHandler, "/ws/clock")
                .setAllowedOrigins("*");
    }
}
