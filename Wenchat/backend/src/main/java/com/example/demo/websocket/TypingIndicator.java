package com.example.demo.websocket;

import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TypingIndicator {

    private Long userId;
    private Long roomId;
    private String username;
    private String displayName;
    private LocalDateTime timestamp;
    private boolean isTyping;
}
