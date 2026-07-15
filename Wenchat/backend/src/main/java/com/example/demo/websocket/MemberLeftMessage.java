package com.example.demo.websocket;

import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MemberLeftMessage {

    private Long roomId;
    private Long userId;
    private String username;
    private String displayName;
    private String reason; // "left" hoặc "kicked"
    private LocalDateTime timestamp;
}
