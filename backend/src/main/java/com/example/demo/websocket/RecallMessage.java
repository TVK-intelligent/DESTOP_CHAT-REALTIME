package com.example.demo.websocket;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecallMessage {
    
    private Long messageId;
    private Long userId;
    private Long roomId;
}
