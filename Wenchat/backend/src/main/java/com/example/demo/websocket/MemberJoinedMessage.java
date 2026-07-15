package com.example.demo.websocket;

import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MemberJoinedMessage {

    private Long roomId;
    private Long userId;
    private String username;
    private String displayName;
    private LocalDateTime timestamp;
}
