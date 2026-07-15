package com.example.demo.websocket;

import lombok.*;

import java.time.LocalDateTime;

/**
 * DTO cho read receipt event (khi user đánh dấu tin nhắn/phòng là đã đọc)
 * Được broadcast qua /topic/room/{roomId}/read-status
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReadReceipt {
    private Long roomId;
    private Long userId;
    private String username;
    private String displayName;

    // Type: "MESSAGE" (đánh dấu 1 message) hoặc "ROOM" (đánh dấu tất cả trong
    // phòng)
    private String receiptType; // MESSAGE, ROOM

    // Nếu receiptType = MESSAGE
    private Long messageId;

    // Nếu receiptType = ROOM: số messages vừa được đánh dấu
    private Integer markedCount;

    private LocalDateTime timestamp;
}
