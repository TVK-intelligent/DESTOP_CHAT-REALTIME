package com.example.demo.controller;

import com.example.demo.dto.ChatRoomDto;
import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.RoomMember;
import com.example.demo.service.ChatRoomService;
import com.example.demo.service.UserService;
import com.example.demo.service.RoomMemberService;
import com.example.demo.websocket.MemberLeftMessage;
import com.example.demo.websocket.MemberJoinedMessage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/rooms")
public class ChatRoomController {

        private final ChatRoomService chatRoomService;
        private final UserService userService;
        private final RoomMemberService roomMemberService;
        private final SimpMessagingTemplate messagingTemplate;
        private final com.example.demo.service.BannedMemberService bannedMemberService;

        @PostMapping
        public ResponseEntity<ChatRoomDto> createRoom(@RequestBody ChatRoomDto request,
                        Authentication authentication) {
                log.info("📨 Create room request received: {}", request);
                log.info("   - name: {}", request.getName());
                log.info("   - description: {}", request.getDescription());
                log.info("   - isPrivate: {}", request.isPrivate());

                String username = authentication.getName();
                Long ownerId = userService.getUserByUsernameEntity(username)
                                .orElseThrow(() -> new RuntimeException("User not found"))
                                .getId();

                ChatRoom room = chatRoomService.createRoom(request.getName(), request.getDescription(), ownerId,
                                request.isPrivate());
                log.info(" Room created: id={}, isPrivate={}", room.getId(), room.isPrivate());

                ChatRoomDto roomDto = convertToDto(room);

                // Broadcast new room to all connected users
                log.info("📢 Broadcasting new room event to all users");
                messagingTemplate.convertAndSend("/topic/rooms", new java.util.HashMap<String, Object>() {
                        {
                                put("type", "ROOM_CREATED");
                                put("room", roomDto);
                                put("timestamp", LocalDateTime.now());
                        }
                });

                return ResponseEntity.ok(roomDto);
        }

        @GetMapping
        public ResponseEntity<List<ChatRoomDto>> getAllRooms() {
                List<ChatRoomDto> rooms = chatRoomService.getAllRooms().stream()
                                .map(this::convertToDto)
                                .collect(Collectors.toList());
                return ResponseEntity.ok(rooms);
        }

        /**
         * Lấy danh sách phòng mà người dùng có quyền truy cập
         * (phòng công khai + phòng riêng tư mà người dùng là thành viên)
         */
        @GetMapping("/accessible")
        public ResponseEntity<List<ChatRoomDto>> getAccessibleRooms(Authentication authentication) {
                String username = authentication.getName();
                Long userId = userService.getUserByUsernameEntity(username)
                                .orElseThrow(() -> new RuntimeException("User not found"))
                                .getId();

                List<ChatRoomDto> rooms = chatRoomService.getAccessibleRooms(userId).stream()
                                .map(this::convertToDto)
                                .collect(Collectors.toList());
                return ResponseEntity.ok(rooms);
        }

        /**
         * Lấy danh sách phòng của người dùng (chỉ phòng mà người dùng là thành viên)
         */
        @GetMapping("/my-rooms")
        public ResponseEntity<List<ChatRoomDto>> getMyRooms(Authentication authentication) {
                String username = authentication.getName();
                Long userId = userService.getUserByUsernameEntity(username)
                                .orElseThrow(() -> new RuntimeException("User not found"))
                                .getId();

                List<ChatRoomDto> rooms = chatRoomService.getUserRooms(userId).stream()
                                .map(this::convertToDto)
                                .collect(Collectors.toList());
                return ResponseEntity.ok(rooms);
        }

        @GetMapping("/public")
        public ResponseEntity<List<ChatRoomDto>> getPublicRooms(
                        @RequestParam(required = false) Long userId,
                        java.security.Principal principal) {
                List<ChatRoom> rooms;

                // If userId provided, filter out banned rooms
                if (userId != null) {
                        rooms = chatRoomService.getPublicRoomsForUser(userId);
                } else if (principal != null) {
                        // Try to get userId from principal
                        var user = userService.getUserByUsername(principal.getName());
                        if (user != null) {
                                rooms = chatRoomService.getPublicRoomsForUser(user.getId());
                        } else {
                                rooms = chatRoomService.getPublicRooms();
                        }
                } else {
                        rooms = chatRoomService.getPublicRooms();
                }

                List<ChatRoomDto> roomDtos = rooms.stream()
                                .map(this::convertToDto)
                                .collect(Collectors.toList());
                return ResponseEntity.ok(roomDtos);
        }

        @GetMapping("/owner/{ownerId}")
        public ResponseEntity<List<ChatRoomDto>> getRoomsByOwner(@PathVariable Long ownerId) {
                List<ChatRoomDto> rooms = chatRoomService.getRoomsByOwner(ownerId).stream()
                                .map(this::convertToDto)
                                .collect(Collectors.toList());
                return ResponseEntity.ok(rooms);
        }

        @GetMapping("/{id}")
        public ResponseEntity<ChatRoomDto> getRoomById(@PathVariable Long id) {
                ChatRoom room = chatRoomService.getRoomById(id)
                                .orElseThrow(() -> new RuntimeException("Room not found"));
                return ResponseEntity.ok(convertToDto(room));
        }

        /**
         * Join a room
         */
        @PostMapping("/{id}/join")
        @Transactional
        public ResponseEntity<?> joinRoom(@PathVariable Long id, Authentication authentication) {
                try {
                        String username = authentication.getName();
                        Long userId = userService.getUserByUsernameEntity(username)
                                        .orElseThrow(() -> new RuntimeException("User not found"))
                                        .getId();

                        log.info("👤 User {} attempting to join room {}", userId, id);

                        ChatRoom room = chatRoomService.getRoomById(id)
                                        .orElseThrow(() -> new RuntimeException("Room not found"));

                        // Check if user is already a member
                        if (roomMemberService.isRoomMember(id, userId)) {
                                log.info("User {} is already a member of room {}", userId, id);
                                return ResponseEntity.ok(Map.of("message", "You are already a member of this room"));
                        }

                        // Get user entity
                        var userEntity = userService.getUserByIdEntity(userId)
                                        .orElseThrow(() -> new RuntimeException("User not found"));

                        // Add user as member using RoomMember entity
                        RoomMember member = RoomMember.builder()
                                        .room(room)
                                        .user(userEntity)
                                        .role(RoomMember.Role.MEMBER)
                                        .build();
                        roomMemberService.saveMember(member);
                        log.info("✅ User {} joined room {}", userId, id);

                        // Broadcast member joined event
                        MemberJoinedMessage joinedMessage = MemberJoinedMessage.builder()
                                        .roomId(id)
                                        .userId(userId)
                                        .username(userEntity.getUsername())
                                        .displayName(userEntity.getDisplayName())
                                        .timestamp(LocalDateTime.now())
                                        .build();

                        messagingTemplate.convertAndSend("/topic/room/" + id + "/members", joinedMessage);
                        log.info("📢 Broadcasted member joined event to room {}", id);

                        return ResponseEntity.ok(Map.of(
                                        "message", "Joined room successfully",
                                        "roomId", id,
                                        "roomName", room.getName()));
                } catch (Exception e) {
                        log.error("❌ Error joining room:", e);
                        return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
                }
        }

        @PutMapping("/{id}")
        public ResponseEntity<ChatRoomDto> updateRoom(@PathVariable Long id, @RequestBody ChatRoomDto request) {
                ChatRoom room = chatRoomService.getRoomById(id)
                                .orElseThrow(() -> new RuntimeException("Room not found"));
                room.setName(request.getName());
                room.setDescription(request.getDescription());
                room.setAvatarUrl(request.getAvatarUrl());
                room.setMaxMembers(request.getMaxMembers());
                ChatRoom updated = chatRoomService.saveRoom(room);
                return ResponseEntity.ok(convertToDto(updated));
        }

        /**
         * Cập nhật giới hạn thành viên của phòng (chỉ chủ phòng)
         */
        @PutMapping("/{id}/max-members")
        @Transactional
        public ResponseEntity<?> updateMaxMembers(@PathVariable Long id,
                        @RequestParam(required = false) Integer maxMembers,
                        Authentication authentication) {
                String username = authentication.getName();
                Long userId = userService.getUserByUsernameEntity(username)
                                .orElseThrow(() -> new RuntimeException("User not found"))
                                .getId();

                ChatRoom room = chatRoomService.getRoomById(id)
                                .orElseThrow(() -> new RuntimeException("Room not found"));

                // Kiểm tra quyền - chỉ chủ phòng mới được cập nhật
                if (!room.getOwner().getId().equals(userId)) {
                        return ResponseEntity.status(403).body("Only room owner can update max members");
                }

                // Kiểm tra hợp lệ
                if (maxMembers != null && maxMembers < 1) {
                        return ResponseEntity.badRequest().body("Max members must be greater than 0");
                }

                room.setMaxMembers(maxMembers);
                ChatRoom updated = chatRoomService.saveRoom(room);

                return ResponseEntity.ok(new java.util.HashMap<String, Object>() {
                        {
                                put("id", updated.getId());
                                put("maxMembers", updated.getMaxMembers());
                                put("message", "Max members updated successfully");
                        }
                });
        }

        @GetMapping("/{id}/owner")
        @Transactional(readOnly = true)
        public ResponseEntity<?> getRoomOwner(@PathVariable Long id) {
                ChatRoom room = chatRoomService.getRoomById(id)
                                .orElseThrow(() -> new RuntimeException("Room not found"));

                return ResponseEntity.ok(Map.of(
                                "roomId", room.getId(),
                                "roomName", room.getName(),
                                "ownerId", room.getOwner() != null ? room.getOwner().getId() : null,
                                "ownerName", room.getOwner() != null ? room.getOwner().getUsername() : null));
        }

        @DeleteMapping("/{id}")
        @Transactional
        public ResponseEntity<?> deleteRoom(@PathVariable Long id, Authentication authentication) {
                try {
                        String username = authentication.getName();
                        Long userId = userService.getUserByUsernameEntity(username)
                                        .orElseThrow(() -> new RuntimeException("User not found"))
                                        .getId();

                        log.info(" DELETE ROOM ATTEMPT: roomId={}, userId={}, username={}", id, userId, username);

                        // Check room exists
                        ChatRoom room = chatRoomService.getRoomById(id)
                                        .orElseThrow(() -> new RuntimeException("Room not found"));

                        log.info(" Room found: id={}, name={}, owner={}", id, room.getName(), room.getOwner());

                        // Get owner ID directly from room object
                        Long ownerId = room.getOwner().getId();
                        log.info("🔍 Owner check: userId={}, ownerId={}, equals={}", userId, ownerId,
                                        userId.equals(ownerId));

                        // Check if the user is the room owner
                        if (!userId.equals(ownerId)) {
                                log.warn("❌ DELETE FAILED: userId={} != ownerId={}", userId, ownerId);
                                return ResponseEntity.status(403).body("Only room owner can delete the room");
                        }

                        // Delete the room
                        chatRoomService.deleteRoom(id);
                        log.info(" Room {} deleted successfully by user {}", id, userId);

                        // Broadcast room deleted event to all users
                        log.info("📢 Broadcasting room deleted event to all users");
                        messagingTemplate.convertAndSend("/topic/rooms", new java.util.HashMap<String, Object>() {
                                {
                                        put("type", "ROOM_DELETED");
                                        put("roomId", id);
                                        put("timestamp", LocalDateTime.now());
                                }
                        });

                        return ResponseEntity.ok("Room deleted successfully");
                } catch (Exception e) {
                        log.error("❌ ERROR deleting room:", e);
                        return ResponseEntity.status(500).body("Error: " + e.getMessage());
                }
        }

        @GetMapping("/{id}/members")
        @Transactional(readOnly = true)
        public ResponseEntity<List<Object>> getRoomMembers(@PathVariable Long id) {
                ChatRoom room = chatRoomService.getRoomByIdWithMembers(id)
                                .orElseThrow(() -> new RuntimeException("Room not found"));
                List<Object> members = room.getMembers().stream()
                                .map(m -> userService.convertToDto(m.getUser()))
                                .collect(Collectors.toList());
                return ResponseEntity.ok(members);
        }

        /**
         * Lấy danh sách thành viên với thông tin role
         */
        @GetMapping("/{id}/members-with-roles")
        @Transactional(readOnly = true)
        public ResponseEntity<List<Map<String, Object>>> getRoomMembersWithRoles(@PathVariable Long id) {
                ChatRoom room = chatRoomService.getRoomByIdWithMembers(id)
                                .orElseThrow(() -> new RuntimeException("Room not found"));

                List<Map<String, Object>> members = room.getMembers().stream()
                                .map(m -> {
                                        Map<String, Object> memberMap = new java.util.HashMap<>();
                                        memberMap.put("user", userService.convertToDto(m.getUser()));
                                        memberMap.put("role", m.getRole());
                                        memberMap.put("joinedAt", m.getJoinedAt());
                                        return memberMap;
                                })
                                .collect(Collectors.toList());
                return ResponseEntity.ok(members);
        }

        /**
         * Thành viên rời phòng
         */
        @PostMapping("/{id}/leave")
        @Transactional
        public ResponseEntity<?> leaveRoom(@PathVariable Long id, Authentication authentication) {
                try {
                        String username = authentication.getName();
                        Long userId = userService.getUserByUsernameEntity(username)
                                        .orElseThrow(() -> new RuntimeException("User not found"))
                                        .getId();

                        log.info("🚪 User {} attempting to leave room {}", userId, id);

                        ChatRoom room = chatRoomService.getRoomById(id)
                                        .orElseThrow(() -> new RuntimeException("Room not found"));

                        // Chủ phòng không thể rời, phải xóa phòng
                        if (room.getOwner().getId().equals(userId)) {
                                log.warn("❌ Room owner {} tried to leave room {} (must delete instead)", userId, id);
                                return ResponseEntity.status(400)
                                                .body(Map.of("error",
                                                                "Owner cannot leave room. Delete the room instead."));
                        }

                        // Lấy thông tin user trước khi xóa
                        var userEntity = userService.getUserByIdEntity(userId).orElse(null);

                        // Xóa thành viên
                        roomMemberService.removeMember(id, userId);
                        log.info(" User {} left room {} successfully", userId, id);

                        // Broadcast sự kiện rời phòng
                        MemberLeftMessage leftMessage = MemberLeftMessage.builder()
                                        .roomId(id)
                                        .userId(userId)
                                        .username(userEntity != null ? userEntity.getUsername() : "Unknown")
                                        .displayName(userEntity != null ? userEntity.getDisplayName() : "Unknown")
                                        .reason("left")
                                        .timestamp(LocalDateTime.now())
                                        .build();

                        messagingTemplate.convertAndSend("/topic/room/" + id + "/members", leftMessage);
                        log.info("📢 Broadcasted member left event to room {}", id);

                        return ResponseEntity.ok(Map.of(
                                        "message", "You have left the room",
                                        "roomId", id));
                } catch (Exception e) {
                        log.error("❌ Error leaving room:", e);
                        return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
                }
        }

        /**
         * Chủ phòng đuổi thành viên
         */
        @DeleteMapping("/{id}/members/{memberId}")
        @Transactional
        public ResponseEntity<?> kickMember(
                        @PathVariable Long id,
                        @PathVariable Long memberId,
                        Authentication authentication) {
                try {
                        String username = authentication.getName();
                        Long userId = userService.getUserByUsernameEntity(username)
                                        .orElseThrow(() -> new RuntimeException("User not found"))
                                        .getId();

                        log.info("🚫 User {} attempting to kick member {} from room {}", userId, memberId, id);

                        ChatRoom room = chatRoomService.getRoomById(id)
                                        .orElseThrow(() -> new RuntimeException("Room not found"));

                        // Check permission - owner can kick anyone, admin can kick members only
                        if (!roomMemberService.canKickMember(id, userId, memberId)) {
                                log.warn("❌ User {} doesn't have permission to kick {} from room {}", userId, memberId,
                                                id);
                                return ResponseEntity.status(403)
                                                .body(Map.of("error", "You don't have permission to kick this member"));
                        }

                        // Không thể đuổi chính mình
                        if (userId.equals(memberId)) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "Cannot kick yourself"));
                        }

                        // Kiểm tra thành viên tồn tại
                        if (!roomMemberService.isRoomMember(id, memberId)) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "User is not a member of this room"));
                        }

                        // Lấy thông tin user trước khi xóa
                        var memberEntity = userService.getUserByIdEntity(memberId).orElse(null);

                        // Đuổi thành viên
                        roomMemberService.removeMember(id, memberId);
                        log.info(" Member {} kicked from room {} by owner {}", memberId, id, userId);

                        // Broadcast sự kiện đuổi thành viên
                        MemberLeftMessage kickMessage = MemberLeftMessage.builder()
                                        .roomId(id)
                                        .userId(memberId)
                                        .username(memberEntity != null ? memberEntity.getUsername() : "Unknown")
                                        .displayName(memberEntity != null ? memberEntity.getDisplayName() : "Unknown")
                                        .reason("kicked")
                                        .timestamp(LocalDateTime.now())
                                        .build();

                        messagingTemplate.convertAndSend("/topic/room/" + id + "/members", kickMessage);
                        log.info("📢 Broadcasted member kicked event to room {}", id);

                        return ResponseEntity.ok(Map.of(
                                        "message", "Member has been kicked",
                                        "roomId", id,
                                        "memberId", memberId));
                } catch (Exception e) {
                        log.error("❌ Error kicking member:", e);
                        return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
                }
        }

        @Transactional(readOnly = true)
        private ChatRoomDto convertToDto(ChatRoom room) {
                ChatRoomDto dto = new ChatRoomDto();
                dto.setId(room.getId());
                dto.setName(room.getName());
                dto.setDescription(room.getDescription());
                dto.setAvatarUrl(room.getAvatarUrl());
                dto.setIsPrivate(room.isPrivate());
                dto.setMaxMembers(room.getMaxMembers());
                dto.setOwner(userService.convertToDto(room.getOwner()));
                dto.setCreatedAt(room.getCreatedAt());

                // Handle lazy loading for members
                try {
                        dto.setMembers(room.getMembers().stream()
                                        .map(m -> userService.convertToDto(m.getUser()))
                                        .collect(Collectors.toList()));
                        dto.setMemberCount((long) room.getMembers().size());
                } catch (Exception e) {
                        // If members are not loaded, we can either:
                        // 1. Load them separately, or
                        // 2. Set empty list and count to 0
                        log.warn("Could not load members for room {}: {}", room.getId(), e.getMessage());
                        dto.setMembers(List.of());
                        dto.setMemberCount(0L);
                }
                return dto;
        }

        // ==================== ADMIN MANAGEMENT ENDPOINTS ====================

        /**
         * Promote a member to admin (owner only)
         */
        @PostMapping("/{id}/admins/{userId}")
        @Transactional
        public ResponseEntity<?> promoteToAdmin(
                        @PathVariable Long id,
                        @PathVariable Long userId,
                        Authentication authentication) {
                try {
                        String username = authentication.getName();
                        Long requesterId = userService.getUserByUsernameEntity(username)
                                        .orElseThrow(() -> new RuntimeException("User not found"))
                                        .getId();

                        log.info("👑 User {} attempting to promote {} to admin in room {}", requesterId, userId, id);

                        ChatRoom room = chatRoomService.getRoomById(id)
                                        .orElseThrow(() -> new RuntimeException("Room not found"));

                        // Only owner can promote to admin
                        if (!room.getOwner().getId().equals(requesterId)) {
                                return ResponseEntity.status(403)
                                                .body(Map.of("error", "Only room owner can promote to admin"));
                        }

                        // Check if user is a member
                        if (!roomMemberService.isRoomMember(id, userId)) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "User is not a member of this room"));
                        }

                        // Cannot promote owner
                        if (room.getOwner().getId().equals(userId)) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "Cannot change owner's role"));
                        }

                        // Update role to ADMIN
                        roomMemberService.updateMemberRole(id, userId, RoomMember.Role.ADMIN);
                        log.info("✅ User {} promoted to admin in room {}", userId, id);

                        // Broadcast role change
                        messagingTemplate.convertAndSend("/topic/room/" + id + "/members", Map.of(
                                        "type", "ROLE_CHANGED",
                                        "roomId", id,
                                        "userId", userId,
                                        "newRole", "ADMIN",
                                        "timestamp", LocalDateTime.now()));

                        return ResponseEntity.ok(Map.of(
                                        "message", "User promoted to admin",
                                        "roomId", id,
                                        "userId", userId,
                                        "newRole", "ADMIN"));
                } catch (Exception e) {
                        log.error("❌ Error promoting to admin:", e);
                        return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
                }
        }

        /**
         * Demote an admin to member (owner only)
         */
        @DeleteMapping("/{id}/admins/{userId}")
        @Transactional
        public ResponseEntity<?> demoteFromAdmin(
                        @PathVariable Long id,
                        @PathVariable Long userId,
                        Authentication authentication) {
                try {
                        String username = authentication.getName();
                        Long requesterId = userService.getUserByUsernameEntity(username)
                                        .orElseThrow(() -> new RuntimeException("User not found"))
                                        .getId();

                        log.info("⬇️ User {} attempting to demote {} from admin in room {}", requesterId, userId, id);

                        ChatRoom room = chatRoomService.getRoomById(id)
                                        .orElseThrow(() -> new RuntimeException("Room not found"));

                        // Only owner can demote admin
                        if (!room.getOwner().getId().equals(requesterId)) {
                                return ResponseEntity.status(403)
                                                .body(Map.of("error", "Only room owner can demote admin"));
                        }

                        // Check if user is an admin
                        if (!roomMemberService.isRoomAdmin(id, userId)) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "User is not an admin of this room"));
                        }

                        // Update role to MEMBER
                        roomMemberService.updateMemberRole(id, userId, RoomMember.Role.MEMBER);
                        log.info("✅ User {} demoted to member in room {}", userId, id);

                        // Broadcast role change
                        messagingTemplate.convertAndSend("/topic/room/" + id + "/members", Map.of(
                                        "type", "ROLE_CHANGED",
                                        "roomId", id,
                                        "userId", userId,
                                        "newRole", "MEMBER",
                                        "timestamp", LocalDateTime.now()));

                        return ResponseEntity.ok(Map.of(
                                        "message", "Admin demoted to member",
                                        "roomId", id,
                                        "userId", userId,
                                        "newRole", "MEMBER"));
                } catch (Exception e) {
                        log.error("❌ Error demoting admin:", e);
                        return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
                }
        }

        // ==================== BAN MANAGEMENT ENDPOINTS ====================

        /**
         * 🚫 Ban a member from the room (owner/admin only)
         */
        @PostMapping("/{id}/bans/{userId}")
        @Transactional
        public ResponseEntity<?> banMember(
                        @PathVariable Long id,
                        @PathVariable Long userId,
                        @RequestParam(required = false) String reason,
                        Authentication authentication) {
                try {
                        String username = authentication.getName();
                        Long requesterId = userService.getUserByUsernameEntity(username)
                                        .orElseThrow(() -> new RuntimeException("User not found"))
                                        .getId();

                        log.info("🚫 User {} attempting to ban {} from room {}", requesterId, userId, id);

                        ChatRoom room = chatRoomService.getRoomById(id)
                                        .orElseThrow(() -> new RuntimeException("Room not found"));

                        // Check permission - only owner or admin can ban
                        if (!room.getOwner().getId().equals(requesterId)
                                        && !roomMemberService.isRoomAdmin(id, requesterId)) {
                                return ResponseEntity.status(403)
                                                .body(Map.of("error", "Only owner or admin can ban members"));
                        }

                        // Cannot ban owner
                        if (room.getOwner().getId().equals(userId)) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "Cannot ban the room owner"));
                        }

                        // Cannot ban yourself
                        if (requesterId.equals(userId)) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "Cannot ban yourself"));
                        }

                        // Ban the member
                        boolean success = bannedMemberService.banMember(id, userId, requesterId, reason);
                        if (!success) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "User is already banned or ban failed"));
                        }

                        // Also remove from room members
                        var bannedUserEntity = userService.getUserByIdEntity(userId).orElse(null);
                        if (roomMemberService.isRoomMember(id, userId)) {
                                roomMemberService.removeMember(id, userId);

                                // Broadcast member banned event to room
                                MemberLeftMessage banMessage = MemberLeftMessage.builder()
                                                .roomId(id)
                                                .userId(userId)
                                                .username(bannedUserEntity != null ? bannedUserEntity.getUsername()
                                                                : "Unknown")
                                                .displayName(bannedUserEntity != null
                                                                ? bannedUserEntity.getDisplayName()
                                                                : "Unknown")
                                                .reason("banned")
                                                .timestamp(LocalDateTime.now())
                                                .build();

                                messagingTemplate.convertAndSend("/topic/room/" + id + "/members", banMessage);
                        }

                        // 🚫 Notify the banned user directly so they remove the room from their list
                        if (bannedUserEntity != null) {
                                // Use topic instead of user queue for better reliability
                                messagingTemplate.convertAndSend(
                                                "/topic/user/" + bannedUserEntity.getId() + "/banned",
                                                Map.of(
                                                                "type", "BANNED_FROM_ROOM",
                                                                "roomId", id,
                                                                "roomName", room.getName(),
                                                                "reason", reason != null ? reason : "Không có lý do",
                                                                "timestamp", LocalDateTime.now().toString()));
                                log.info("📢 Ban notification sent to /topic/user/{}/banned", bannedUserEntity.getId());
                        }
                        log.info("✅ User {} banned from room {} by {}", userId, id, requesterId);
                        return ResponseEntity.ok(Map.of(
                                        "message", "Member banned successfully",
                                        "roomId", id,
                                        "userId", userId));
                } catch (Exception e) {
                        log.error("❌ Error banning member:", e);
                        return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
                }
        }

        /**
         * ✅ Unban a member from the room (owner/admin only)
         */
        @DeleteMapping("/{id}/bans/{userId}")
        @Transactional
        public ResponseEntity<?> unbanMember(
                        @PathVariable Long id,
                        @PathVariable Long userId,
                        Authentication authentication) {
                try {
                        String username = authentication.getName();
                        Long requesterId = userService.getUserByUsernameEntity(username)
                                        .orElseThrow(() -> new RuntimeException("User not found"))
                                        .getId();

                        log.info("✅ User {} attempting to unban {} from room {}", requesterId, userId, id);

                        ChatRoom room = chatRoomService.getRoomById(id)
                                        .orElseThrow(() -> new RuntimeException("Room not found"));

                        // Check permission - only owner or admin can unban
                        if (!room.getOwner().getId().equals(requesterId)
                                        && !roomMemberService.isRoomAdmin(id, requesterId)) {
                                return ResponseEntity.status(403)
                                                .body(Map.of("error", "Only owner or admin can unban members"));
                        }

                        boolean success = bannedMemberService.unbanMember(id, userId);
                        if (!success) {
                                return ResponseEntity.status(400)
                                                .body(Map.of("error", "User is not banned or unban failed"));
                        }

                        // ✅ Notify the unbanned user so they can see the room again
                        var unbannedUserEntity = userService.getUserByIdEntity(userId).orElse(null);
                        if (unbannedUserEntity != null) {
                                // Use topic instead of user queue for better reliability
                                messagingTemplate.convertAndSend(
                                                "/topic/user/" + unbannedUserEntity.getId() + "/banned",
                                                Map.of(
                                                                "type", "UNBANNED_FROM_ROOM",
                                                                "roomId", id,
                                                                "roomName", room.getName(),
                                                                "isPrivate", room.isPrivate(),
                                                                "timestamp", LocalDateTime.now().toString()));
                                log.info("📢 Unban notification sent to /topic/user/{}/banned",
                                                unbannedUserEntity.getId());
                        }

                        log.info("✅ User {} unbanned from room {}", userId, id);
                        return ResponseEntity.ok(Map.of(
                                        "message", "Member unbanned successfully",
                                        "roomId", id,
                                        "userId", userId));
                } catch (Exception e) {
                        log.error("❌ Error unbanning member:", e);
                        return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
                }
        }

        /**
         * 🔍 Check if a user is banned from the room
         */
        @GetMapping("/{id}/bans/{userId}")
        public ResponseEntity<?> checkBanned(@PathVariable Long id, @PathVariable Long userId) {
                boolean isBanned = bannedMemberService.isBanned(id, userId);
                return ResponseEntity.ok(Map.of(
                                "roomId", id,
                                "userId", userId,
                                "isBanned", isBanned));
        }

        /**
         * 📋 Get all banned members of a room
         */
        @GetMapping("/{id}/bans")
        @Transactional(readOnly = true)
        public ResponseEntity<?> getBannedMembers(@PathVariable Long id) {
                var bannedMembers = bannedMemberService.getBannedMembers(id);
                var result = bannedMembers.stream()
                                .map(ban -> Map.of(
                                                "userId", ban.getUser().getId(),
                                                "username", ban.getUser().getUsername(),
                                                "displayName",
                                                ban.getUser().getDisplayName() != null ? ban.getUser().getDisplayName()
                                                                : ban.getUser().getUsername(),
                                                "reason", ban.getReason() != null ? ban.getReason() : "",
                                                "bannedAt", ban.getBannedAt(),
                                                "bannedById", ban.getBannedBy().getId(),
                                                "bannedByName", ban.getBannedBy().getUsername()))
                                .collect(Collectors.toList());
                return ResponseEntity.ok(result);
        }
}
