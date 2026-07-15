package com.example.demo.service;

import com.example.demo.dto.RoomInviteDto;
import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.Notification;
import com.example.demo.entity.RoomInvite;
import com.example.demo.entity.RoomMember;
import com.example.demo.entity.User;
import com.example.demo.repository.RoomInviteRepository;
import com.example.demo.repository.RoomMemberRepository;
import com.example.demo.service.ipml.RoomInviteIpml;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.Map;
import java.util.HashMap;

import org.springframework.messaging.simp.SimpMessagingTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoomInviteService implements RoomInviteIpml {

    private final RoomInviteRepository roomInviteRepository;
    private final UserService userService;
    private final ChatRoomService chatRoomService;
    private final RoomMemberRepository roomMemberRepository;
    private final NotificationService notificationService;
    private final RoomMemberService roomMemberService;
    private final FriendshipService friendshipService;
    private final SimpMessagingTemplate messagingTemplate;

    @Transactional
    public RoomInvite inviteUserToRoom(Long roomId, Long inviterId, Long inviteeId) {
        log.debug("Inviting user {} to room {} by user {}", inviteeId, roomId, inviterId);

        if (roomId == null || roomId <= 0) {
            throw new IllegalArgumentException("Invalid room id: " + roomId);
        }
        if (inviterId == null || inviterId <= 0) {
            throw new IllegalArgumentException("Invalid inviter id: " + inviterId);
        }
        if (inviteeId == null || inviteeId <= 0) {
            throw new IllegalArgumentException("Invalid invitee id: " + inviteeId);
        }

        User inviter = userService.getUserByIdEntity(inviterId)
                .orElseThrow(() -> new IllegalArgumentException("Inviter not found: " + inviterId));

        User invitee = userService.getUserByIdEntity(inviteeId)
                .orElseThrow(() -> new IllegalArgumentException("Invitee not found: " + inviteeId));

        ChatRoom room = chatRoomService.getRoomById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("Room not found: " + roomId));

        // Check if already member
        if (roomMemberRepository.findByRoomIdAndUserId(roomId, inviteeId).isPresent()) {
            log.warn("User {} is already a member of room {}", inviteeId, roomId);
            throw new IllegalStateException("User is already a member");
        }

        // Check for existing invite
        Optional<RoomInvite> existingInvite = roomInviteRepository.findByRoomIdAndInviteeId(roomId, inviteeId);

        RoomInvite invite;
        if (existingInvite.isPresent()) {
            RoomInvite existing = existingInvite.get();
            // If already PENDING, cannot send again
            if (existing.getStatus() == RoomInvite.Status.PENDING) {
                log.warn("Invite already pending for user {} to room {}", inviteeId, roomId);
                throw new IllegalStateException("Invite already pending");
            }
            // If REJECTED or ACCEPTED, update to new invite (reset to PENDING)
            log.info("Re-inviting user {} to room {} (previous status: {})", inviteeId, roomId, existing.getStatus());
            existing.setStatus(RoomInvite.Status.PENDING);
            existing.setInviter(inviter);
            existing.setCreatedAt(LocalDateTime.now());
            invite = existing;
        } else {
            // Create new invite
            invite = RoomInvite.builder()
                    .room(room)
                    .inviter(inviter)
                    .invitee(invitee)
                    .type(RoomInvite.Type.INVITE)
                    .status(RoomInvite.Status.PENDING)
                    .build();
        }

        // Kiểm tra giới hạn thành viên
        if (room.getMaxMembers() != null) {
            long currentMemberCount = roomMemberRepository.findByRoomId(roomId).size();
            if (currentMemberCount >= room.getMaxMembers()) {
                log.warn("Room {} has reached maximum members limit: {}", roomId, room.getMaxMembers());
                throw new IllegalStateException("Room has reached maximum members limit");
            }
        }

        invite = roomInviteRepository.save(invite);
        log.info("Room invite created successfully: id={}, room={}, invitee={}", invite.getId(), roomId, inviteeId);

        // Create notification
        try {
            notificationService.createNotification(inviteeId, inviterId, Notification.Type.INVITE,
                    "You are invited to join " + room.getName(), "/rooms/" + roomId + "/invites");
        } catch (Exception e) {
            log.error("Failed to create notification for room invite", e);
        }

        // Send WebSocket notification to invitee
        try {
            Map<String, Object> notification = new HashMap<>();
            notification.put("inviteId", invite.getId());
            notification.put("roomId", roomId);
            notification.put("roomName", room.getName());
            notification.put("inviterId", inviterId);
            notification.put("inviterDisplayName",
                    inviter.getDisplayName() != null ? inviter.getDisplayName() : inviter.getUsername());

            // Method 1: Use username as principal (STOMP user queue)
            try {
                messagingTemplate.convertAndSendToUser(
                        invitee.getUsername(),
                        "/queue/room-invites",
                        notification);
                log.info("📨 Room invite sent via user queue to: {}", invitee.getUsername());
            } catch (Exception e) {
                log.warn("Failed to send room invite via user queue: {}", e.getMessage());
            }

            // Method 2: Topic fallback (more reliable)
            try {
                messagingTemplate.convertAndSend(
                        "/topic/room-invites/" + inviteeId,
                        notification);
                log.info("📨 Room invite sent via topic to userId: {}", inviteeId);
            } catch (Exception e) {
                log.warn("Failed to send room invite via topic: {}", e.getMessage());
            }
        } catch (Exception e) {
            log.error("Failed to send WebSocket for room invite", e);
        }

        return invite;
    }

    @Transactional
    public RoomMember acceptInvite(Long inviteId, Long userId) {
        log.debug("Accepting room invite {} by user {}", inviteId, userId);

        if (inviteId == null || inviteId <= 0) {
            throw new IllegalArgumentException("Invalid invite id: " + inviteId);
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Invalid user id: " + userId);
        }

        RoomInvite invite = roomInviteRepository.findById(inviteId)
                .orElseThrow(() -> new IllegalArgumentException("Invite not found: " + inviteId));

        if (!invite.getInvitee().getId().equals(userId)) {
            log.warn("Unauthorized: user {} tried to accept invite {}", userId, inviteId);
            throw new IllegalArgumentException("Unauthorized");
        }

        invite.setStatus(RoomInvite.Status.ACCEPTED);
        roomInviteRepository.save(invite);
        log.info("Room invite accepted: id={}, user={}", inviteId, userId);

        // Add to room members
        RoomMember member = RoomMember.builder()
                .room(invite.getRoom())
                .user(invite.getInvitee())
                .role(RoomMember.Role.MEMBER)
                .build();

        return roomMemberRepository.save(member);
    }

    public List<RoomInvite> getPendingInvites(Long userId) {
        log.debug("Fetching pending invites for user: {}", userId);
        if (userId == null || userId <= 0) {
            return List.of();
        }
        return roomInviteRepository.findByInviteeIdAndStatus(userId, RoomInvite.Status.PENDING);
    }

    public Optional<RoomInvite> getInviteById(Long id) {
        log.debug("Fetching invite by id: {}", id);
        if (id == null || id <= 0) {
            return Optional.empty();
        }
        return roomInviteRepository.findById(id);
    }

    public RoomInvite saveInvite(RoomInvite invite) {
        log.debug("Saving invite: id={}", invite != null ? invite.getId() : "null");
        return roomInviteRepository.save(invite);
    }

    public void deleteInvite(Long id) {
        log.debug("Deleting invite: {}", id);
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Invalid invite id: " + id);
        }
        roomInviteRepository.deleteById(id);
        log.info("Invite deleted successfully: id={}", id);
    }

    // Implement RoomInviteIpml interface methods
    @Override
    @Transactional
    public void sendRoomInvite(Long roomId, Long inviterId, Long inviteeId) {
        log.info("Interface: Sending room invite to user {} for room {}", inviteeId, roomId);
        inviteUserToRoom(roomId, inviterId, inviteeId);
    }

    @Override
    @Transactional
    public void acceptRoomInvite(Long inviteId, Long userId) {
        log.info("Interface: Accepting room invite {} by user {}", inviteId, userId);
        acceptInvite(inviteId, userId);
    }

    @Override
    @Transactional
    public void declineRoomInvite(Long inviteId, Long userId) {
        log.info("Interface: Declining room invite {} by user {}", inviteId, userId);
        if (inviteId == null || inviteId <= 0) {
            throw new IllegalArgumentException("Invalid invite id: " + inviteId);
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Invalid user id: " + userId);
        }

        RoomInvite invite = roomInviteRepository.findById(inviteId)
                .orElseThrow(() -> new IllegalArgumentException("Invite not found: " + inviteId));

        if (!invite.getInvitee().getId().equals(userId)) {
            log.warn("Unauthorized: user {} tried to decline invite {}", userId, inviteId);
            throw new IllegalArgumentException("Unauthorized");
        }

        // Update status to REJECTED instead of deleting
        invite.setStatus(RoomInvite.Status.REJECTED);
        roomInviteRepository.save(invite);
        log.info("Room invite declined: id={}, user={}", inviteId, userId);
    }

    @Override
    public List<RoomInviteDto> getRoomInvites(Long userId) {
        log.info("Interface: Getting room invites for user: {}", userId);
        return getPendingInvites(userId).stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    @Override
    public List<Long> getInvitedRooms(Long userId) {
        log.info("Interface: Getting invited rooms for user: {}", userId);
        return getPendingInvites(userId).stream()
                .map(invite -> invite.getRoom().getId())
                .collect(Collectors.toList());
    }

    /**
     * Lấy danh sách bạn bè của người dùng có thể mời vào phòng
     * (Bạn bè + không phải thành viên phòng + không có lời mời PENDING)
     */
    public List<Object> getAvailableFriendsForRoom(Long roomId, Long userId) {
        log.debug("Getting available friends for room {} by user {}", roomId, userId);

        // Lấy danh sách bạn bè thông qua FriendshipService
        List<User> friends = friendshipService.getFriendsEntity(userId).stream()
                .map(friendship -> {
                    // Nếu userId là user, thì lấy friend; nếu userId là friend, thì lấy user
                    return friendship.getUser().getId().equals(userId)
                            ? friendship.getFriend()
                            : friendship.getUser();
                })
                .collect(Collectors.toList());

        // Lấy danh sách thành viên phòng hiện tại
        List<Long> memberIds = roomMemberRepository.findByRoomId(roomId).stream()
                .map(member -> member.getUser().getId())
                .collect(Collectors.toList());

        // Lấy danh sách những người đang được mời (PENDING - chưa trả lời)
        // Người đã từ chối (REJECTED) có thể được mời lại
        List<Long> pendingInvitedIds = roomInviteRepository.findByRoomIdAndStatus(roomId, RoomInvite.Status.PENDING)
                .stream()
                .map(invite -> invite.getInvitee().getId())
                .collect(Collectors.toList());

        // Lọc bạn bè có thể mời
        return friends.stream()
                .filter(friend -> !memberIds.contains(friend.getId()) && !pendingInvitedIds.contains(friend.getId()))
                .map(userService::convertToDto)
                .collect(Collectors.toList());
    }

    /**
     * Lấy danh sách người dùng đã được mời vào phòng (đang chờ)
     */
    public List<Object> getInvitedUsersForRoom(Long roomId) {
        log.debug("Getting invited users for room {}", roomId);

        return roomInviteRepository.findByRoomIdAndStatus(roomId, RoomInvite.Status.PENDING).stream()
                .map(invite -> userService.convertToDto(invite.getInvitee()))
                .collect(Collectors.toList());
    }

    private RoomInviteDto convertToDto(RoomInvite invite) {
        if (invite == null) {
            return null;
        }

        RoomInviteDto dto = new RoomInviteDto();
        dto.setId(invite.getId());
        dto.setRoomId(invite.getRoom().getId());
        dto.setRoomName(invite.getRoom().getName());
        dto.setInviter(userService.convertToDto(invite.getInviter()));
        dto.setInvitee(userService.convertToDto(invite.getInvitee()));
        dto.setType(invite.getType());
        dto.setStatus(invite.getStatus());
        dto.setCreatedAt(invite.getCreatedAt());
        return dto;
    }
}
