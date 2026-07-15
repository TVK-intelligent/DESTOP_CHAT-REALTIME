package com.example.demo.websocket;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Thông báo gửi qua WebSocket
 * Được broadcast khi có:
 * - Tin nhắn mới
 * - Lời mời kết bạn
 * - Lời mời vào phòng
 * - Sự thay đổi trạng thái
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class NotificationMessage {
    /**
     * ID của notification
     */
    private Long id;

    /**
     * Loại notification
     */
    private NotificationType type;

    /**
     * ID của người gửi notification (có thể là user hoặc system)
     */
    private Long fromUserId;

    /**
     * Tên hiển thị của người gửi
     */
    private String fromUserDisplayName;

    /**
     * Username của người gửi
     */
    private String fromUserUsername;

    /**
     * ID của người nhận notification (nếu có)
     */
    private Long toUserId;

    /**
     * Nội dung chính của notification
     */
    private String title;

    /**
     * Mô tả chi tiết
     */
    private String message;

    /**
     * Dữ liệu thêm (JSON)
     * VD: roomName, roomId, roomInviteId, etc.
     */
    private String data;

    /**
     * Đã đọc?
     */
    @Builder.Default
    private boolean read = false;

    /**
     * Thời gian tạo
     */
    private LocalDateTime createdAt;

    /**
     * Enum định nghĩa loại notification
     */
    public enum NotificationType {
        MESSAGE, // Tin nhắn mới
        FRIEND_REQUEST, // Lời mời kết bạn
        ROOM_INVITE, // Lời mời vào phòng
        USER_JOINED, // Người dùng vào phòng
        USER_LEFT, // Người dùng rời phòng
        STATUS_CHANGED, // Trạng thái user thay đổi
        SYSTEM // Thông báo hệ thống
    }
}
