package com.example.demo.dto;

import com.example.demo.entity.Notification;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDto {
    private Long id;
    private Long userId;
    private UserDto fromUser;
    private Notification.Type type;
    private String content;
    private String link;
    private boolean isRead;
    private LocalDateTime createdAt;
}
