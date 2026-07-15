package com.example.demo.websocket;

import com.example.demo.entity.User;
import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserStatusMessage {

    private Long userId;
    private String username;
    private String displayName;
    private User.Status status;
    private Boolean isOnline; 
    private LocalDateTime timestamp;
}
