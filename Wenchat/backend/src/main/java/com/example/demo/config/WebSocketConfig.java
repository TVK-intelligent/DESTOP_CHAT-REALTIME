package com.example.demo.config;

import com.example.demo.util.JwtUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import com.example.demo.service.UserDetailsServiceImpl;
import com.example.demo.websocket.TerminalWebSocketHandler;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;

@Slf4j
@EnableWebSocketMessageBroker
@EnableWebSocket
@Configuration
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer, WebSocketConfigurer {

    private final JwtUtil jwtUtil;
    private final UserDetailsServiceImpl userDetailsService;
    private final TerminalWebSocketHandler terminalHandler;
    private final WebSocketHandshakeInterceptor handshakeInterceptor;

    public WebSocketConfig(JwtUtil jwtUtil, UserDetailsServiceImpl userDetailsService,
            TerminalWebSocketHandler terminalHandler, WebSocketHandshakeInterceptor handshakeInterceptor) {
        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
        this.terminalHandler = terminalHandler;
        this.handshakeInterceptor = handshakeInterceptor;
    }

    /**
     * Đăng ký STOMP endpoint
     * Endpoint: /ws
     * Hỗ trợ SockJS fallback
     */
    @Override
    public void registerStompEndpoints(@NonNull StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .addInterceptors(handshakeInterceptor) // Add handshake interceptor to extract JWT from query param
                .setAllowedOriginPatterns("*") // Allow all origins for WebSocket
                .withSockJS()
                .setClientLibraryUrl("https://cdn.jsdelivr.net/npm/sockjs-client@1/dist/sockjs.min.js");

        // Also add native WebSocket endpoint without SockJS
        registry.addEndpoint("/ws-native")
                .addInterceptors(handshakeInterceptor) // Add handshake interceptor
                .setAllowedOriginPatterns("*");

        // Public endpoint for web terminal (no authentication required)
        registry.addEndpoint("/ws-chat")
                .setAllowedOriginPatterns("*")
                .withSockJS();
    }

    /**
     * Đăng ký WebSocket handler cho terminal
     */
    @Override
    public void registerWebSocketHandlers(
            @NonNull org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry registry) {
        registry.addHandler(terminalHandler, "/terminal-ws")
                .setAllowedOrigins("*");
    }

    /**
     * Cấu hình message broker
     * - /topic: Broadcast messages
     * - /queue: Private messages
     * - /app: Client destination prefix
     * - /user: User-specific prefix
     */
    @Override
    public void configureMessageBroker(@NonNull MessageBrokerRegistry registry) {
        registry.enableSimpleBroker(
                "/topic", // Broadcast destinations
                "/queue", // Private destinations
                "/user" // User-specific destinations
        );

        registry.setApplicationDestinationPrefixes("/app"); // Client -> Server prefix
        registry.setUserDestinationPrefix("/user"); // Private message prefix
    }

    /**
     * Cấu hình inbound channel interceptor cho STOMP authentication
     */
    @Override
    public void configureClientInboundChannel(@NonNull ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
                StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);

                if (StompCommand.CONNECT.equals(accessor.getCommand())) {
                    try {
                        // Try to get JWT token from Authorization header (priority 1)
                        String authHeader = accessor.getFirstNativeHeader("Authorization");
                        String jwt = null;

                        if (authHeader != null && authHeader.startsWith("Bearer ")) {
                            jwt = authHeader.substring(7);
                            log.debug("🔍 Found JWT in Authorization header");
                        } else {
                            // Try to get JWT from query parameter (for ngrok compatibility, priority 2)
                            String nativeHeaders = accessor.getFirstNativeHeader("token");
                            if (nativeHeaders != null && !nativeHeaders.isEmpty()) {
                                jwt = nativeHeaders;
                                log.debug("🔍 Found JWT in query parameter (ngrok mode)");
                            }
                        }

                        log.debug("🔍 WebSocket CONNECT - Authorization: {}, token param: {}",
                                authHeader != null ? "present" : "null",
                                accessor.getFirstNativeHeader("token") != null ? "present" : "null");

                        if (jwt != null && !jwt.isEmpty()) {
                            log.info("🔓 Attempting to authenticate WebSocket with JWT token");

                            try {
                                // Extract username từ token
                                String username = jwtUtil.extractUsername(jwt);

                                if (username != null) {
                                    // Load user details
                                    UserDetails userDetails = userDetailsService.loadUserByUsername(username);

                                    // Validate token
                                    if (jwtUtil.validateToken(jwt, userDetails)) {
                                        // Create authentication token
                                        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                                                userDetails, null, userDetails.getAuthorities());

                                        // Store in SecurityContextHolder
                                        SecurityContextHolder.getContext().setAuthentication(auth);

                                        // Set principal in STOMP header
                                        accessor.setUser(auth);

                                        log.info("✅ WebSocket user authenticated: {}", username);
                                    } else {
                                        log.warn("❌ Invalid JWT token for WebSocket");
                                        // Continue anyway - allow temporary connection
                                    }
                                } else {
                                    log.warn("❌ Could not extract username from JWT");
                                    // Continue anyway
                                }
                            } catch (Exception e) {
                                log.warn("⚠️ Error validating JWT for WebSocket: {}", e.getMessage());
                                // Continue anyway - user can still connect
                            }
                        } else {
                            log.debug("⚠️ No valid JWT found in Authorization header or query parameter");
                            // Allow connection without auth for now (for testing)
                        }
                    } catch (Exception e) {
                        log.error("❌ Error during WebSocket authentication setup", e);
                        // Don't reject - allow connection to continue
                    }
                }

                if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                    String destination = accessor.getDestination();
                    var user = accessor.getUser();
                    String username = user != null ? user.getName() : "unknown";
                    log.debug("👤 User {} subscribed to: {}", username, destination);
                }

                if (StompCommand.DISCONNECT.equals(accessor.getCommand())) {
                    var user = accessor.getUser();
                    String username = user != null ? user.getName() : "unknown";
                    log.info("👋 User {} disconnected", username);
                }

                return message;
            }
        });
    }

    /**
     * Cấu hình outbound channel interceptor
     */
    @Override
    public void configureClientOutboundChannel(@NonNull ChannelRegistration registration) {
        if (registration != null) {
            registration.taskExecutor().corePoolSize(2).maxPoolSize(10).queueCapacity(1000);
        }
    }
}
