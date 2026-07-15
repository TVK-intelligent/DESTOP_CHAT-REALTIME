package com.example.demo.dto;

import com.example.demo.entity.Message;
import lombok.Data;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class MessageDto {
    private Long id;
    private Long roomId;
    private Long senderId;
    private Long recipientId; // 📨 For private messages
    private UserDto sender;
    private String content;
    private String fileName;
    private Message.MessageType messageType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private boolean deleted;
    private boolean recalled;
    private boolean isRead;
    private LocalDateTime readAt;

    // 🆕 Thêm trường trực tiếp cho frontend dễ sử dụng
    private String senderUsername;
    private String senderDisplayName;

    // 🆕 Thêm trường thông tin người thu hồi
    private Long recalledByUserId;
    private String recalledByUsername;
    private String recalledByDisplayName;
}
