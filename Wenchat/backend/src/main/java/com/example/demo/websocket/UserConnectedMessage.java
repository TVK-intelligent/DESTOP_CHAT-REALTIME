package com.example.demo.websocket;

import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserConnectedMessage {

    private String sessionId;
    private LocalDateTime timestamp;
    private int activeUsers;
}
