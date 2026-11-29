package com.pokerclock.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pokerclock.model.vo.ClockSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ClockBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(ClockBroadcaster.class);

    private final ObjectMapper objectMapper;
    private final Map<String, SessionInfo> sessions = new ConcurrentHashMap<String, SessionInfo>();

    public ClockBroadcaster(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void register(WebSocketSession session, Long tournamentId) {
        WebSocketSession decorated = new ConcurrentWebSocketSessionDecorator(session, 10_000, 512 * 1024);
        sessions.put(session.getId(), new SessionInfo(decorated, tournamentId));
    }

    public void subscribe(String sessionId, Long tournamentId) {
        SessionInfo info = sessions.get(sessionId);
        if (info != null) {
            info.tournamentId = tournamentId;
        }
    }

    public void unregister(String sessionId) {
        sessions.remove(sessionId);
    }

    public void sendTo(String sessionId, Object payload) {
        SessionInfo info = sessions.get(sessionId);
        if (info == null) {
            return;
        }
        try {
            send(sessionId, info, objectMapper.writeValueAsString(payload));
        } catch (Exception e) {
            log.debug("发送 WebSocket 快照失败: {}", e.getMessage());
            unregister(sessionId);
        }
    }

    @EventListener
    public void onSnapshot(ClockSnapshot snapshot) {
        if (snapshot == null || snapshot.getTournamentId() == null) {
            return;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(snapshot);
        } catch (Exception e) {
            log.warn("序列化计时快照失败: {}", e.getMessage());
            return;
        }
        for (Map.Entry<String, SessionInfo> entry : sessions.entrySet()) {
            SessionInfo info = entry.getValue();
            if (snapshot.getTournamentId().equals(info.tournamentId)) {
                try {
                    send(entry.getKey(), info, json);
                } catch (Exception e) {
                    unregister(entry.getKey());
                }
            }
        }
    }

    private void send(String sessionId, SessionInfo info, String json) throws Exception {
        WebSocketSession session = info.session;
        if (!session.isOpen()) {
            unregister(sessionId);
            return;
        }
        session.sendMessage(new TextMessage(json));
    }

    private static class SessionInfo {
        private final WebSocketSession session;
        private volatile Long tournamentId;

        private SessionInfo(WebSocketSession session, Long tournamentId) {
            this.session = session;
            this.tournamentId = tournamentId;
        }
    }
}
