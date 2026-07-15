package com.example.demo.websocket;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.LocalDateTime;

/**
 * WebSocket Controller xử lý Notifications
 * 
 * Subscribe: /user/{userId}/topic/notifications
 * Gửi: /app/notifications/subscribe
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class NotificationController {

    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Subscribe to notifications
     * Client gửi: /app/notifications/subscribe
     * Server gửi về: /user/{userId}/topic/notifications
     */
    @SubscribeMapping("/notifications/subscribe")
    public String subscribeToNotifications(Principal principal) {
        String userId = principal.getName();
        log.info("👤 User {} subscribed to notifications", userId);
        return "Subscribed to notifications";
    }

    /**
     * Broadcast notification cho một user cụ thể
     * Được gọi từ các service khác (khi có message mới, lời mời, etc)
     * 
     * VD: sendNotificationToUser(userId, notification)
     * Sẽ gửi đến: /user/{userId}/topic/notifications
     */
    public void sendNotificationToUser(Long userId, NotificationMessage notification) {
        if (notification.getCreatedAt() == null) {
            notification.setCreatedAt(LocalDateTime.now());
        }

        if (userId != null) {
            log.info(" Sending notification to user {}: {}", userId, notification.getType());
            @SuppressWarnings("null")
            String userIdStr = userId.toString();
            messagingTemplate.convertAndSendToUser(
                    userIdStr,
                    "/topic/notifications",
                    notification);
        }
    }

    /**
     * Broadcast notification cho múi user (VD: tất cả thành viên phòng)
     */
    public void sendNotificationToUsers(Iterable<Long> userIds, NotificationMessage notification) {
        if (notification.getCreatedAt() == null) {
            notification.setCreatedAt(LocalDateTime.now());
        }

        userIds.forEach(userId -> {
            if (userId != null) {
                log.info(" Broadcasting notification to user {}: {}", userId, notification.getType());
                @SuppressWarnings("null")
                String userIdStr = userId.toString();
                messagingTemplate.convertAndSendToUser(
                        userIdStr,
                        "/topic/notifications",
                        notification);
            }
        });
    }

    /**
     * Test endpoint để gửi test notification
     * Client gửi: /app/notifications/test
     */
    @MessageMapping("/notifications/test")
    public void testNotification(@Payload String message, Principal principal) {
        String userId = principal.getName();
        log.info("Test notification from user {}: {}", userId, message);

        NotificationMessage notification = NotificationMessage.builder()
                .type(NotificationMessage.NotificationType.SYSTEM)
                .title("🧪 Test Notification")
                .message(message)
                .fromUserId(Long.parseLong(userId))
                .createdAt(LocalDateTime.now())
                .build();

        sendNotificationToUser(Long.parseLong(userId), notification);
    }
}
