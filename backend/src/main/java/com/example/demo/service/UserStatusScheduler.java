package com.example.demo.service;

import com.example.demo.entity.User;
import com.example.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserStatusScheduler {

    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    // Timeout sau 50 giây không nhận heartbeat (backup timeout)
    // Client sends heartbeat every 12 seconds
    // Scheduler checks every 10 seconds
    // Timeout buffer: 50s = heartbeat(12) + scheduler interval(10) + network
    // delay(28)
    // This prevents flickering from race condition between scheduler and heartbeat
    // arrival
    private static final long HEARTBEAT_TIMEOUT_SECONDS = 50;

    /**
     * Chạy mỗi 10 giây để kiểm tra backup timeout
     * Client sends heartbeat every 12 seconds
     * Timeout: 50 seconds without heartbeat (heartbeat 12s + scheduler 10s +
     * latency 28s)
     * Scheduler interval: 10 seconds
     * Expected: WebSocket disconnect sets OFFLINE immediately (~2-5s)
     * Fallback: only triggers if truly offline/crashed for 50+ seconds
     */
    @Scheduled(fixedDelay = 10000, initialDelay = 3000)
    public void checkAndUpdateUserStatuses() {
        try {
            LocalDateTime cutoffTime = LocalDateTime.now().minusSeconds(HEARTBEAT_TIMEOUT_SECONDS);

            // Tìm tất cả users đang ONLINE nhưng lastHeartbeat quá lâu (app đã close/crash)
            List<User> onlineUsers = userRepository.findByStatus(User.Status.ONLINE);

            int updatedCount = 0;
            for (User user : onlineUsers) {
                if (user.getLastHeartbeat() == null || user.getLastHeartbeat().isBefore(cutoffTime)) {
                    log.warn("⏱️ User {} heartbeat timeout (last: {}), setting to OFFLINE",
                            user.getId(), user.getLastHeartbeat());

                    user.setStatus(User.Status.OFFLINE);
                    userRepository.save(user);
                    updatedCount++;

                    // Broadcast status change
                    try {
                        String statusJson = String.format(
                                "{\"userId\":%d,\"username\":\"%s\",\"displayName\":\"%s\",\"status\":\"OFFLINE\",\"isOnline\":false,\"timestamp\":\"%s\"}",
                                user.getId(),
                                user.getUsername(),
                                user.getDisplayName() != null ? user.getDisplayName() : "",
                                LocalDateTime.now());
                        messagingTemplate.convertAndSend("/topic/user-status", statusJson);
                    } catch (Exception e) {
                        log.error("Error broadcasting status change for user {}: {}", user.getId(), e.getMessage());
                    }
                }
            }

            if (updatedCount > 0) {
                log.info(" Updated {} users to OFFLINE due to heartbeat timeout", updatedCount);
            }
        } catch (Exception e) {
            log.error("❌ Error in checkAndUpdateUserStatuses: {}", e.getMessage(), e);
        }
    }

    /**
     * Chạy khi application start để set tất cả users thành OFFLINE
     * (vì không thể biết trạng thái thực tế sau khi restart)
     */
    @Scheduled(initialDelay = 2000, fixedDelay = Long.MAX_VALUE)
    public void initializeAllUsersOfflineOnStartup() {
        try {
            log.info("🔴 Initializing: Setting all users to OFFLINE on application startup...");

            List<User> allUsers = userRepository.findAll();
            int offlineCount = 0;

            for (User user : allUsers) {
                if (user.getStatus() == User.Status.ONLINE) {
                    user.setStatus(User.Status.OFFLINE);
                    user.setLastHeartbeat(LocalDateTime.now());
                    userRepository.save(user);
                    offlineCount++;
                }
            }

            log.info(" Application startup: Set {} users to OFFLINE", offlineCount);
        } catch (Exception e) {
            log.error("❌ Error initializing user statuses: {}", e.getMessage(), e);
        }
    }
}
