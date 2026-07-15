package com.example.demo.websocket;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PrivateMessage {

    private Long senderId;
    private Long recipientId;
    private String content;
    private String senderUsername;
}
