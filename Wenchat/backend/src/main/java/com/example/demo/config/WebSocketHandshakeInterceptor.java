package com.example.demo.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Slf4j
@Component
public class WebSocketHandshakeInterceptor implements HandshakeInterceptor {

    public WebSocketHandshakeInterceptor() {
    }

    @Override
    public boolean beforeHandshake(@NonNull ServerHttpRequest request, @NonNull ServerHttpResponse response,
            @NonNull WebSocketHandler wsHandler, @NonNull Map<String, Object> attributes) {
        try {
            // Extract token from query parameter
            String query = request.getURI().getQuery();
            log.debug("🔍 WebSocket handshake - Query string: {}", query);

            if (query != null && query.contains("token=")) {
                String token = null;
                String[] params = query.split("&");

                for (String param : params) {
                    if (param.startsWith("token=")) {
                        token = param.substring(6);
                        break;
                    }
                }

                if (token != null && !token.isEmpty()) {
                    log.info("✅ Found JWT token in query parameter during handshake");
                    // Store token in attributes for later use in STOMP interceptor
                    attributes.put("jwt_token", token);
                    return true;
                }
            }

            log.debug("⚠️ No JWT token found in query parameter");
            // Allow connection to proceed even without token
            return true;
        } catch (Exception e) {
            log.warn("⚠️ Error in WebSocket handshake interceptor: {}", e.getMessage());
            // Allow connection to proceed
            return true;
        }
    }

    @Override
    public void afterHandshake(@NonNull ServerHttpRequest request, @NonNull ServerHttpResponse response,
            @NonNull WebSocketHandler wsHandler, @Nullable Exception exception) {
        if (exception != null) {
            log.error("❌ WebSocket handshake failed: {}", exception.getMessage());
        } else {
            log.debug("✅ WebSocket handshake successful");
        }
    }
}
