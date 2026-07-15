package com.example.demo.websocket;

import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatMessage {

    private Long id;
    private Long roomId;
    private Long senderId;
    private Long recipientId; // 📨 Cho tin nhắn riêng tư
    private String senderUsername;
    private String senderDisplayName;
    private String content;
    private String fileName;
    private MessageType messageType;
    private LocalDateTime timestamp;
    private boolean recalled;

    public enum MessageType {
        TEXT, IMAGE, FILE, TYPING, NOTIFICATION, SYSTEM, VOICE
    }
}
