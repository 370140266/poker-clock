package com.pokerclock.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.vo.ClockSnapshot;
import com.pokerclock.service.TimerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class ClockWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ClockWebSocketHandler.class);

    private final ClockBroadcaster broadcaster;
    private final TimerService timerService;
    private final ObjectMapper objectMapper;

    public ClockWebSocketHandler(ClockBroadcaster broadcaster, TimerService timerService,
                                 ObjectMapper objectMapper) {
        this.broadcaster = broadcaster;
        this.timerService = timerService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long tournamentId = tournamentIdFromQuery(session);
        broadcaster.register(session, tournamentId);
        if (tournamentId != null) {
            sendInitial(session.getId(), tournamentId);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            JsonNode root = objectMapper.readTree(message.getPayload());
            String type = root.path("type").asText("");
            if ("ping".equals(type)) {
                Map<String, Object> pong = new LinkedHashMap<String, Object>();
                pong.put("type", "pong");
                pong.put("serverNow", System.currentTimeMillis());
                broadcaster.sendTo(session.getId(), pong);
                return;
            }
            if ("subscribe".equals(type)) {
                JsonNode idNode = root.get("tournamentId");
                if (idNode != null && idNode.canConvertToLong()) {
                    Long tournamentId = idNode.asLong();
                    broadcaster.subscribe(session.getId(), tournamentId);
                    sendInitial(session.getId(), tournamentId);
                }
            }
        } catch (Exception e) {
            log.debug("忽略无法解析的 WebSocket 消息: {}", e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        broadcaster.unregister(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("WebSocket 传输异常: {}", exception.getMessage());
        broadcaster.unregister(session.getId());
    }

    private void sendInitial(String sessionId, Long tournamentId) {
        try {
            ClockSnapshot snapshot = timerService.snapshot(tournamentId);
            broadcaster.sendTo(sessionId, snapshot);
        } catch (BizException e) {
            Map<String, Object> error = new LinkedHashMap<String, Object>();
            error.put("type", "error");
            error.put("code", e.getCode());
            error.put("message", e.getMessage());
            broadcaster.sendTo(sessionId, error);
        }
    }

    private Long tournamentIdFromQuery(WebSocketSession session) {
        if (session.getUri() == null) {
            return null;
        }
        try {
            MultiValueMap<String, String> params = UriComponentsBuilder.fromUri(session.getUri())
                    .build().getQueryParams();
            String value = params.getFirst("tournamentId");
            return value == null || value.trim().isEmpty() ? null : Long.valueOf(value.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
