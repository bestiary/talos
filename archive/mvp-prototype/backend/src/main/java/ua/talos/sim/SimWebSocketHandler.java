package ua.talos.sim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import ua.talos.sim.model.SimStateView;

import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SimWebSocketHandler extends TextWebSocketHandler {

    private final SimulationEngine engine;
    private final ObjectMapper mapper;
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, String> sessionRoles = new ConcurrentHashMap<>();

    public SimWebSocketHandler(SimulationEngine engine, ObjectMapper mapper) {
        this.engine = engine;
        this.mapper = mapper;
        this.engine.addTickListener(this::broadcastState);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String role = extractRole(session.getUri());
        sessions.put(session.getId(), session);
        sessionRoles.put(session.getId(), role);
        engine.setConnectedSeats(sessions.size());
        sendToSession(session, role);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        try {
            JsonNode node = mapper.readTree(message.getPayload());
            if ("SET_ROLE".equalsIgnoreCase(node.path("type").asText())) {
                String role = node.path("role").asText("EXCON").toUpperCase();
                sessionRoles.put(session.getId(), role);
                sendToSession(session, role);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
        sessionRoles.remove(session.getId());
        engine.setConnectedSeats(sessions.size());
    }

    private void broadcastState(SimulationEngine eng) {
        if (sessions.isEmpty()) return;
        // Cache serialized payload per unique active role (EXCON, BLUE, RED) -> minimal CPU for 30+ seats!
        Map<String, String> payloadByRole = new HashMap<>();
        for (Map.Entry<String, WebSocketSession> entry : sessions.entrySet()) {
            WebSocketSession s = entry.getValue();
            if (!s.isOpen()) continue;
            String role = sessionRoles.getOrDefault(entry.getKey(), "EXCON");
            try {
                String json = payloadByRole.computeIfAbsent(role, r -> serializeState(eng.buildStateView(r)));
                if (json != null) {
                    synchronized (s) {
                        if (s.isOpen()) s.sendMessage(new TextMessage(json));
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private void sendToSession(WebSocketSession s, String role) {
        if (!s.isOpen()) return;
        try {
            String json = serializeState(engine.buildStateView(role));
            if (json != null) {
                synchronized (s) {
                    if (s.isOpen()) s.sendMessage(new TextMessage(json));
                }
            }
        } catch (Exception ignored) {}
    }

    private String serializeState(SimStateView view) {
        try {
            return mapper.writeValueAsString(view);
        } catch (Exception e) {
            return null;
        }
    }

    private String extractRole(URI uri) {
        if (uri == null || uri.getQuery() == null) return "EXCON";
        for (String param : uri.getQuery().split("&")) {
            String[] kv = param.split("=");
            if (kv.length == 2 && "role".equalsIgnoreCase(kv[0])) {
                return kv[1].toUpperCase();
            }
        }
        return "EXCON";
    }
}
