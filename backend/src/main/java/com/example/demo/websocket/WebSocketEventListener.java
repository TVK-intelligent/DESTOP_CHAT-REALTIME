package com.example.demo.websocket;

import com.example.demo.entity.User;
import com.example.demo.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketEventListener {

    private final SimpMessagingTemplate messagingTemplate;
    private final UserService userService;

    // Lưu trữ các session hiện tại (dùng để tracking users online)
    private static final Set<String> activeSessions = new HashSet<>();

    // Map từ sessionId -> userId để tracking
    private static final Map<String, Long> sessionUserMap = new HashMap<>();

    /**
     * Xử lý sự kiện kết nối WebSocket
     */
    @EventListener
    public void handleWebSocketConnectListener(SessionConnectedEvent event) {
        StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = headerAccessor.getSessionId();

        log.info("New WebSocket connection established. Session ID: {}", sessionId);
        activeSessions.add(sessionId);
        log.info("Total active sessions: {}", activeSessions.size());

        // 🔴 FIX: Register userId for this session to handle disconnect properly
        try {
            var user = headerAccessor.getUser();
            if (user != null) {
                String username = user.getName();
                var userOpt = userService.getUserByUsernameEntity(username);
                if (userOpt.isPresent()) {
                    Long userId = userOpt.get().getId();
                    sessionUserMap.put(sessionId, userId);
                    log.info("✅ Registered session {} for user {} ({})", sessionId, userId, username);
                }
            }
        } catch (Exception e) {
            log.error("Error registering user session: {}", e.getMessage());
        }

        // Có thể gửi thông báo cho tất cả client rằng có user mới kết nối
        try {
            UserConnectedMessage message = UserConnectedMessage.builder()
                    .sessionId(sessionId)
                    .timestamp(LocalDateTime.now())
                    .activeUsers(activeSessions.size())
                    .build();

            messagingTemplate.convertAndSend("/topic/user-connected", message);
            log.debug("Connection notification sent");
        } catch (Exception e) {
            log.error("Error sending connection notification: {}", e.getMessage());
        }
    }

    /**
     * Xử lý sự kiện ngắt kết nối WebSocket
     * Tự động set user thành OFFLINE khi disconnect
     */
    @EventListener
    public void handleWebSocketDisconnectListener(SessionDisconnectEvent event) {
        StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = headerAccessor.getSessionId();

        if (sessionId != null) {
            activeSessions.remove(sessionId);

            // Lấy userId từ sessionId
            Long userId = sessionUserMap.remove(sessionId);

            log.info("WebSocket connection disconnected. Session ID: {}", sessionId);
            if (userId != null) {
                log.info("User {} disconnected", userId);

                try {
                    // Lấy user từ database
                    var userOpt = userService.getUserByIdEntity(userId);
                    if (userOpt.isPresent()) {
                        User user = userOpt.get();

                        // Set status thành OFFLINE
                        user.setStatus(User.Status.OFFLINE);
                        user.setLastHeartbeat(LocalDateTime.now());
                        userService.saveUserEntity(user);

                        log.info(" User {} set to OFFLINE", userId);

                        // Broadcast status change tới tất cả clients
                        UserStatusMessage statusMessage = UserStatusMessage.builder()
                                .userId(userId)
                                .username(user.getUsername())
                                .displayName(user.getDisplayName())
                                .status(User.Status.OFFLINE)
                                .isOnline(false)
                                .timestamp(LocalDateTime.now())
                                .build();

                        log.info("🔴 Broadcasting OFFLINE status to /topic/user-status: {}", statusMessage);
                        messagingTemplate.convertAndSend("/topic/user-status", statusMessage);
                        log.info(" Broadcast sent successfully");
                    }
                } catch (Exception e) {
                    log.error("Error setting user offline: {}", e.getMessage(), e);
                }
            }

            log.info("Total active sessions: {}", activeSessions.size());

            // Gửi thông báo cho tất cả client rằng có user ngắt kết nối
            try {
                UserDisconnectedMessage message = UserDisconnectedMessage.builder()
                        .sessionId(sessionId)
                        .timestamp(LocalDateTime.now())
                        .activeUsers(activeSessions.size())
                        .build();

                messagingTemplate.convertAndSend("/topic/user-disconnected", message);
                log.debug("Disconnection notification sent");
            } catch (Exception e) {
                log.error("Error sending disconnection notification: {}", e.getMessage());
            }
        }
    }

    /**
     * Đăng ký userId cho session hiện tại
     * Gọi từ client khi kết nối thành công
     */
    public static void registerUserSession(String sessionId, Long userId) {
        sessionUserMap.put(sessionId, userId);
        log.info("Registered session {} for user {}", sessionId, userId);
    }

    /**
     * Lấy số lượng users online hiện tại
     */
    public static int getActiveUsersCount() {
        return activeSessions.size();
    }

    /**
     * Kiểm tra session có active không
     */
    public static boolean isSessionActive(String sessionId) {
        return activeSessions.contains(sessionId);
    }
}
