package com.example.demo.service;

import com.example.demo.dto.FriendshipDto;
import com.example.demo.entity.Friendship;
import com.example.demo.entity.Notification;
import com.example.demo.entity.User;
import com.example.demo.repository.FriendshipRepository;
import com.example.demo.service.ipml.FriendShipIpml;
import com.example.demo.websocket.FriendRequestNotification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FriendshipService implements FriendShipIpml {

    private final FriendshipRepository friendshipRepository;
    @Lazy
    private final UserService userService;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;

    @Transactional
    public Friendship sendFriendRequestEntity(Long userId, Long friendId) {
        log.debug("Sending friend request from user {} to user {}", userId, friendId);

        // Validate inputs
        if (userId.equals(friendId)) {
            log.warn("User {} tried to send friend request to themselves", userId);
            throw new IllegalArgumentException("Cannot send friend request to yourself");
        }

        // Check if already friends (bidirectional)
        if (friendshipRepository.findByUserIdAndFriendIdAndStatus(userId, friendId, Friendship.Status.ACCEPTED)
                .isPresent() ||
                friendshipRepository.findByUserIdAndFriendIdAndStatus(friendId, userId, Friendship.Status.ACCEPTED)
                        .isPresent()) {
            log.warn("Users {} and {} are already friends", userId, friendId);
            throw new IllegalStateException("You are already friends with this user");
        }

        // Check if already pending request (bidirectional) - only block if PENDING, not
        // REJECTED
        Optional<Friendship> existingRequest = friendshipRepository.findByUserIdAndFriendId(userId, friendId);
        if (existingRequest.isPresent()) {
            Friendship existing = existingRequest.get();
            if (existing.getStatus() == Friendship.Status.PENDING) {
                log.warn("Friend request already exists from user {} to user {}", userId, friendId);
                throw new IllegalStateException("You already sent a friend request to this user");
            } else if (existing.getStatus() == Friendship.Status.REJECTED) {
                // Delete the old rejected request to allow resending
                log.info("Deleting old rejected request from user {} to user {}", userId, friendId);
                friendshipRepository.delete(existing);
            }
        }

        Optional<Friendship> reverseRequest = friendshipRepository.findByUserIdAndFriendId(friendId, userId);
        if (reverseRequest.isPresent()) {
            Friendship reverse = reverseRequest.get();
            if (reverse.getStatus() == Friendship.Status.PENDING) {
                log.warn("Friend request already exists from user {} to user {}", friendId, userId);
                throw new IllegalStateException(
                        "This user already sent you a friend request. Please accept it instead");
            } else if (reverse.getStatus() == Friendship.Status.REJECTED) {
                // Delete the old rejected request to allow resending
                log.info("Deleting old rejected reverse request from user {} to user {}", friendId, userId);
                friendshipRepository.delete(reverse);
            }
        }

        User user = userService.getUserByIdEntity(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        User friend = userService.getUserByIdEntity(friendId)
                .orElseThrow(() -> new IllegalArgumentException("Friend not found: " + friendId));

        Friendship friendship = Friendship.builder()
                .user(user)
                .friend(friend)
                .status(Friendship.Status.PENDING)
                .build();

        friendship = friendshipRepository.save(friendship);
        log.info("Friend request sent from user {} to user {}", userId, friendId);

        String senderName = Optional.ofNullable(user.getDisplayName()).orElse(user.getUsername());

        try {
            notificationService.createNotification(
                    friendId,
                    userId,
                    Notification.Type.FRIEND_REQUEST,
                    senderName + " sent you a friend request",
                    "/friends");
        } catch (Exception e) {
            log.error("Failed to create notification for friend request", e);
        }

        // 🔔 Send real-time WebSocket notification to recipient
        try {
            FriendRequestNotification wsNotification = FriendRequestNotification.builder()
                    .friendRequestId(friendship.getId())
                    .fromUserId(userId)
                    .fromUserDisplayName(user.getDisplayName())
                    .fromUserUsername(user.getUsername())
                    .fromUserAvatar(user.getAvatarUrl())
                    .toUserId(friendId)
                    .status("PENDING")
                    .eventType(FriendRequestNotification.FriendEventType.REQUEST_SENT.name())
                    .timestamp(LocalDateTime.now())
                    .build();

            // Method 1: Use username as principal (STOMP user queue)
            try {
                messagingTemplate.convertAndSendToUser(
                        friend.getUsername(),
                        "/queue/friend-requests",
                        wsNotification);
                log.info("👋 Friend request sent via user queue to: {}", friend.getUsername());
            } catch (Exception e) {
                log.warn("Failed to send via user queue: {}", e.getMessage());
            }

            // Method 2: Topic fallback (more reliable)
            try {
                messagingTemplate.convertAndSend(
                        "/topic/friend-requests/" + friendId,
                        wsNotification);
                log.info("👋 Friend request sent via topic to userId: {}", friendId);
            } catch (Exception e) {
                log.warn("Failed to send via topic: {}", e.getMessage());
            }

        } catch (Exception e) {
            log.error("Failed to send WebSocket friend request notification", e);
        }

        return friendship;
    }

    @Transactional
    public Friendship acceptFriendRequestEntity(Long friendshipId, Long userId) {
        log.debug("Accepting friend request {} by user {}", friendshipId, userId);

        Friendship friendship = friendshipRepository.findById(friendshipId)
                .orElseThrow(() -> new IllegalArgumentException("Friendship not found: " + friendshipId));

        if (!friendship.getFriend().getId().equals(userId)) {
            log.warn("Unauthorized access: user {} tried to accept friendship {}", userId, friendshipId);
            throw new IllegalArgumentException("Unauthorized");
        }

        friendship.setStatus(Friendship.Status.ACCEPTED);
        friendship = friendshipRepository.save(friendship);
        log.info("Friend request {} accepted by user {}", friendshipId, userId);

        // Create reverse friendship (bidirectional) if it doesn't exist
        Optional<Friendship> reverseFriendship = friendshipRepository.findByUserIdAndFriendId(
                friendship.getFriend().getId(), friendship.getUser().getId());

        if (reverseFriendship.isEmpty()) {
            Friendship reverseFriendshipRecord = Friendship.builder()
                    .user(friendship.getFriend())
                    .friend(friendship.getUser())
                    .status(Friendship.Status.ACCEPTED)
                    .build();
            friendshipRepository.save(reverseFriendshipRecord);
            log.info("Created reverse friendship from user {} to user {}",
                    friendship.getFriend().getId(), friendship.getUser().getId());
        }

        // Create notification
        try {
            notificationService.createNotification(friendship.getUser().getId(), friendship.getFriend().getId(),
                    Notification.Type.FRIEND_REQUEST,
                    friendship.getFriend().getDisplayName() + " accepted your friend request", "/friends");
        } catch (Exception e) {
            log.error("Failed to create notification for accepted friend request", e);
        }

        // 🔔 Send real-time WebSocket notification to BOTH users to refresh friend
        // lists
        try {
            FriendRequestNotification wsNotification = FriendRequestNotification.builder()
                    .friendRequestId(friendship.getId())
                    .fromUserId(friendship.getFriend().getId())
                    .fromUserDisplayName(friendship.getFriend().getDisplayName())
                    .fromUserUsername(friendship.getFriend().getUsername())
                    .fromUserAvatar(friendship.getFriend().getAvatarUrl())
                    .toUserId(friendship.getUser().getId())
                    .status("ACCEPTED")
                    .eventType(FriendRequestNotification.FriendEventType.REQUEST_ACCEPTED.name())
                    .timestamp(LocalDateTime.now())
                    .build();

            // Notify the original sender that their request was accepted
            messagingTemplate.convertAndSendToUser(
                    friendship.getUser().getUsername(),
                    "/queue/friend-requests",
                    wsNotification);
            log.info("👋 Friend request accepted notification sent to: {}", friendship.getUser().getUsername());

            // Also send topic fallback
            messagingTemplate.convertAndSend(
                    "/topic/friend-requests/" + friendship.getUser().getId(),
                    wsNotification);

        } catch (Exception e) {
            log.error("Failed to send WebSocket friend acceptance notification", e);
        }

        return friendship;
    }

    public List<Friendship> getFriendsEntity(Long userId) {
        log.debug("Fetching friends for user {}", userId);
        List<Friendship> sent = friendshipRepository.findByUserIdAndStatus(userId, Friendship.Status.ACCEPTED);
        List<Friendship> received = friendshipRepository.findByFriendIdAndStatus(userId, Friendship.Status.ACCEPTED);
        sent.addAll(received);
        return sent;
    }

    public List<Friendship> getPendingRequests(Long userId) {
        log.debug("Fetching pending friend requests for user {}", userId);
        return friendshipRepository.findByFriendIdAndStatus(userId, Friendship.Status.PENDING);
    }

    public Optional<Friendship> getFriendship(Long userId, Long friendId) {
        return friendshipRepository.findByUserIdAndFriendId(userId, friendId);
    }

    public Friendship saveFriendship(Friendship friendship) {
        return friendshipRepository.save(friendship);
    }

    @Transactional
    public void deleteFriendship(Long id) {
        log.debug("Deleting friendship {}", id);

        // Get friendship details before deletion to send notification
        Friendship friendship = friendshipRepository.findById(id).orElse(null);

        friendshipRepository.deleteById(id);

        // Also delete reverse friendship if exists
        if (friendship != null) {
            Optional<Friendship> reverseFriendship = friendshipRepository.findByUserIdAndFriendId(
                    friendship.getFriend().getId(), friendship.getUser().getId());
            reverseFriendship.ifPresent(f -> friendshipRepository.deleteById(f.getId()));

            // 🔔 Send WebSocket notification to both parties to refresh friend lists
            try {
                FriendRequestNotification wsNotification = FriendRequestNotification.builder()
                        .friendRequestId(id)
                        .fromUserId(friendship.getUser().getId())
                        .fromUserDisplayName(friendship.getUser().getDisplayName())
                        .fromUserUsername(friendship.getUser().getUsername())
                        .toUserId(friendship.getFriend().getId())
                        .status("REMOVED")
                        .eventType(FriendRequestNotification.FriendEventType.FRIEND_REMOVED.name())
                        .timestamp(LocalDateTime.now())
                        .build();

                // Notify the friend that they were removed
                messagingTemplate.convertAndSendToUser(
                        friendship.getFriend().getUsername(),
                        "/queue/friend-requests",
                        wsNotification);
                log.info("👋 Friend removed notification sent to: {}", friendship.getFriend().getUsername());

                // Also send topic fallback
                messagingTemplate.convertAndSend(
                        "/topic/friend-requests/" + friendship.getFriend().getId(),
                        wsNotification);

                // Notify the user who removed the friend (for UI refresh)
                messagingTemplate.convertAndSendToUser(
                        friendship.getUser().getUsername(),
                        "/queue/friend-requests",
                        wsNotification);
                messagingTemplate.convertAndSend(
                        "/topic/friend-requests/" + friendship.getUser().getId(),
                        wsNotification);

            } catch (Exception e) {
                log.error("Failed to send WebSocket friend removal notification", e);
            }
        }
    }

    // Implement FriendShipIpml interface methods
    @Override
    @Transactional
    public void sendFriendRequest(Long userId, Long friendId) {
        log.info("Interface: Sending friend request from {} to {}", userId, friendId);
        sendFriendRequestEntity(userId, friendId);
    }

    @Override
    @Transactional
    public void acceptFriendRequest(Long userId, Long friendId) {
        log.info("Interface: Accepting friend request between {} and {}", userId, friendId);
        Friendship friendship = friendshipRepository.findByUserIdAndFriendId(friendId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Friend request not found"));
        acceptFriendRequestEntity(friendship.getId(), userId);
    }

    @Override
    @Transactional
    public void declineFriendRequest(Long userId, Long friendId) {
        log.info("Interface: Declining friend request between {} and {}", userId, friendId);
        Friendship friendship = friendshipRepository.findByUserIdAndFriendId(friendId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Friend request not found"));
        friendshipRepository.delete(friendship);
    }

    @Override
    public List<Long> getFriends(Long userId) {
        return getFriendsEntity(userId).stream()
                .map(f -> f.getUser().getId().equals(userId) ? f.getFriend().getId() : f.getUser().getId())
                .collect(Collectors.toList());
    }

    @Override
    public List<Long> getFriendRequests(Long userId) {
        return getPendingRequests(userId).stream()
                .map(f -> f.getUser().getId())
                .collect(Collectors.toList());
    }

    @Override
    public List<FriendshipDto> getFriendshipDtos(Long userId) {
        return getFriendsEntity(userId).stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    private FriendshipDto convertToDto(Friendship friendship) {
        if (friendship == null) {
            return null;
        }

        FriendshipDto dto = new FriendshipDto();
        dto.setId(friendship.getId());
        dto.setUser(userService.convertToDto(friendship.getUser()));
        dto.setFriend(userService.convertToDto(friendship.getFriend()));
        dto.setStatus(friendship.getStatus());
        dto.setCreatedAt(friendship.getCreatedAt());
        return dto;
    }
}
