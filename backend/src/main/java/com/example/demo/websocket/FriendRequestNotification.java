package com.example.demo.websocket;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 👥 Thông báo lời mời kết bạn gửi qua WebSocket
 * Được gửi khi:
 * - Người A gửi lời mời kết bạn cho B
 * - Người B chấp nhận/từ chối lời mời
 * - Hủy kết bạn
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class FriendRequestNotification {

    /**
     * ID của yêu cầu kết bạn
     */
    private Long friendRequestId;

    /**
     * ID của người gửi lời mời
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
     * Avatar của người gửi
     */
    private String fromUserAvatar;

    /**
     * ID của người nhận lời mời
     */
    private Long toUserId;

    /**
     * Trạng thái lời mời: PENDING, ACCEPTED, REJECTED, CANCELLED
     */
    private String status;

    /**
     * Loại sự kiện: REQUEST_SENT, REQUEST_ACCEPTED, REQUEST_REJECTED,
     * FRIEND_REMOVED
     */
    private String eventType;

    /**
     * Thời gian gửi/cập nhật
     */
    private LocalDateTime timestamp;

    /**
     * Enum định nghĩa loại sự kiện
     */
    public enum FriendEventType {
        REQUEST_SENT, // Gửi lời mời kết bạn
        REQUEST_ACCEPTED, // Chấp nhận lời mời
        REQUEST_REJECTED, // Từ chối lời mời
        REQUEST_CANCELLED, // Hủy lời mời
        FRIEND_REMOVED // Xóa bạn
    }
}
