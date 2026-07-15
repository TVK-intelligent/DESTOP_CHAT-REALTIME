package com.example.demo.service.ipml;

import com.example.demo.dto.NotificationDto;
import java.util.List;

public interface NotificationIpml {

    public void sendNotification(Long userId, String message);

    public List<NotificationDto> getUnreadNotifications(Long userId);

    public List<NotificationDto> getAllNotifications(Long userId);

    public void markAsRead(Long notificationId);

    public void deleteNotification(Long notificationId);
}
