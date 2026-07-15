package com.example.demo.service;

import com.example.demo.dto.NotificationDto;
import com.example.demo.entity.Notification;
import com.example.demo.entity.User;
import com.example.demo.repository.NotificationRepository;
import com.example.demo.service.ipml.NotificationIpml;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService implements NotificationIpml {

    private final NotificationRepository notificationRepository;
    private final UserService userService;

    @Transactional
    public Notification createNotification(Long userId, Notification.Type type, String content, String link) {
        return createNotification(userId, null, type, content, link);
    }

    @Transactional
    public Notification createNotification(Long userId, Long fromUserId, Notification.Type type, String content,
            String link) {
        log.debug("Creating notification for user: {}, from user: {}, type: {}", userId, fromUserId, type);

        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Invalid user id: " + userId);
        }
        if (type == null) {
            throw new IllegalArgumentException("Notification type cannot be null");
        }
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Notification content cannot be empty");
        }

        User user = userService.getUserByIdEntity(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        User fromUser = null;
        if (fromUserId != null && fromUserId > 0) {
            fromUser = userService.getUserByIdEntity(fromUserId)
                    .orElseThrow(() -> new IllegalArgumentException("From user not found: " + fromUserId));
        }

        Notification notification = Notification.builder()
                .user(user)
                .fromUser(fromUser)
                .type(type)
                .content(content)
                .link(link)
                .isRead(false)
                .build();

        notification = notificationRepository.save(notification);
        log.info("Notification created successfully: id={}, user={}, fromUser={}, type={}", notification.getId(),
                userId, fromUserId, type);

        return notification;
    }

    public List<Notification> getUnreadNotificationsEntity(Long userId) {
        log.debug("Fetching unread notifications for user: {}", userId);
        if (userId == null || userId <= 0) {
            return List.of();
        }
        return notificationRepository.findByUserIdAndIsReadFalseOrderByCreatedAtDesc(userId);
    }

    public List<Notification> getAllNotificationsEntity(Long userId) {
        log.debug("Fetching all notifications for user: {}", userId);
        if (userId == null || userId <= 0) {
            return List.of();
        }
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional
    public Notification markAsReadEntity(Long notificationId) {
        log.debug("Marking notification as read: {}", notificationId);
        if (notificationId == null || notificationId <= 0) {
            throw new IllegalArgumentException("Invalid notification id: " + notificationId);
        }

        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found: " + notificationId));

        notification.setRead(true);
        notification = notificationRepository.save(notification);
        log.info("Notification marked as read: id={}", notificationId);

        return notification;
    }

    public void deleteNotificationById(Long id) {
        log.debug("Deleting notification: {}", id);
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Invalid notification id: " + id);
        }
        notificationRepository.deleteById(id);
        log.info("Notification deleted successfully: id={}", id);
    }

    public Optional<Notification> getNotificationByIdEntity(Long id) {
        log.debug("Fetching notification by id: {}", id);
        if (id == null || id <= 0) {
            return Optional.empty();
        }
        return notificationRepository.findById(id);
    }

    // Implement NotificationIpml interface methods
    @Override
    @Transactional
    public void sendNotification(Long userId, String message) {
        log.info("Interface: Sending notification to user: {}", userId);
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Invalid user id: " + userId);
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Message cannot be empty");
        }

        User user = userService.getUserByIdEntity(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        Notification notification = Notification.builder()
                .user(user)
                .type(Notification.Type.MESSAGE)
                .content(message)
                .isRead(false)
                .build();

        notificationRepository.save(notification);
        log.info("Notification sent successfully to user: {}", userId);
    }

    @Override
    public List<NotificationDto> getUnreadNotifications(Long userId) {
        log.info("Interface: Getting unread notifications for user: {}", userId);
        return getUnreadNotificationsEntity(userId).stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    @Override
    public List<NotificationDto> getAllNotifications(Long userId) {
        log.info("Interface: Getting all notifications for user: {}", userId);
        return getAllNotificationsEntity(userId).stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void markAsRead(Long notificationId) {
        log.info("Interface: Marking notification as read: {}", notificationId);
        markAsReadEntity(notificationId);
    }

    @Override
    @Transactional
    public void deleteNotification(Long notificationId) {
        log.info("Interface: Deleting notification: {}", notificationId);
        deleteNotificationById(notificationId);
    }

    private NotificationDto convertToDto(Notification notification) {
        if (notification == null) {
            return null;
        }
        NotificationDto dto = new NotificationDto();
        dto.setId(notification.getId());
        dto.setUserId(notification.getUser().getId());
        dto.setFromUser(
                notification.getFromUser() != null ? userService.convertToDto(notification.getFromUser()) : null);
        dto.setType(notification.getType());
        dto.setContent(notification.getContent());
        dto.setLink(notification.getLink());
        dto.setRead(notification.isRead());
        dto.setCreatedAt(notification.getCreatedAt());
        return dto;
    }
}
