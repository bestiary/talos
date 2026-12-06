package ua.talos.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import ua.talos.sim.SimWebSocketHandler;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final SimWebSocketHandler simWebSocketHandler;

    public WebSocketConfig(SimWebSocketHandler simWebSocketHandler) {
        this.simWebSocketHandler = simWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(simWebSocketHandler, "/ws/sim")
                .setAllowedOriginPatterns("*");
    }
}
