package com.example.demo.websocket;

import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.Message;
import com.example.demo.entity.User;
import com.example.demo.event.MessageSentEvent;
import com.example.demo.repository.MessageRepository;
import com.example.demo.service.MessageService;
import com.example.demo.service.UserService;
import com.example.demo.service.RoomMemberService;
import com.example.demo.service.ChatRoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.time.LocalDateTime;

@Slf4j
@Controller
@RequiredArgsConstructor
public class ChatMessageController {

        private final MessageService messageService;
        private final UserService userService;
        private final RoomMemberService roomMemberService;
        private final ChatRoomService chatRoomService;
        private final SimpMessagingTemplate messagingTemplate;
        private final MessageRepository messageRepository;
        private final com.example.demo.service.BannedMemberService bannedMemberService;

        /**
         * Xử lý tin nhắn văn bản gửi vào phòng chat
         * Client gửi message tới: /app/chat/room/{roomId}
         * Broadcast đến: /topic/room/{roomId}
         */
        @MessageMapping("/chat/room/{roomId}")
        @SendTo("/topic/room/{roomId}")
        public ChatMessage handleChatMessage(@DestinationVariable Long roomId, @Payload ChatMessage chatMessage) {
                log.info("═══════════════════════════════════════════════════════════");
                log.info("🔵 RECEIVED CHAT MESSAGE");
                log.info("═══════════════════════════════════════════════════════════");
                log.info("📍 Room ID: {}", roomId);
                log.info("👤 Sender ID: {}", chatMessage.getSenderId());
                log.info("💬 Content: {}", chatMessage.getContent());
                log.info("⏰ Timestamp: {}", chatMessage.getTimestamp());
                log.info("📝 Message Type: {}", chatMessage.getMessageType());
                log.info("═══════════════════════════════════════════════════════════");

                try {
                        if (chatMessage.getContent() == null || chatMessage.getContent().isBlank()) {
                                log.warn("⚠️ Empty message received for room {}", roomId);
                                return null;
                        }

                        // 🚫 Check if sender is banned from this room
                        if (bannedMemberService.isBanned(roomId, chatMessage.getSenderId())) {
                                log.warn("🚫 BLOCKED: Banned user {} tried to send message to room {}",
                                                chatMessage.getSenderId(), roomId);
                                ChatMessage error = ChatMessage.builder()
                                                .messageType(ChatMessage.MessageType.SYSTEM)
                                                .content("Bạn đã bị cấm khỏi phòng này và không thể gửi tin nhắn.")
                                                .timestamp(LocalDateTime.now())
                                                .build();
                                return error;
                        }

                        // Xác định loại tin nhắn
                        Message.MessageType messageType = chatMessage.getMessageType() != null
                                        ? Message.MessageType.valueOf(chatMessage.getMessageType().toString())
                                        : Message.MessageType.TEXT;

                        // Lưu tin nhắn vào database - THIS MUST COMPLETE BEFORE SENDING TO CLIENT
                        log.debug("💾 Attempting to save message to database...");
                        Message savedMessage = messageService.sendMessage(
                                        roomId,
                                        chatMessage.getSenderId(),
                                        chatMessage.getContent(),
                                        messageType,
                                        chatMessage.getFileName(),
                                        null);
                        log.debug("💾 Message persisted to database with ID: {}", savedMessage.getId());

                        // Lấy thông tin người gửi
                        User sender = userService.getUserByIdEntity(chatMessage.getSenderId()).orElse(null);
                        if (sender == null) {
                                log.error("❌ Sender not found: {}", chatMessage.getSenderId());
                                return null;
                        }

                        // Chuẩn bị response
                        ChatMessage response = ChatMessage.builder()
                                        .id(savedMessage.getId())
                                        .roomId(roomId)
                                        .senderId(sender.getId())
                                        .senderUsername(sender.getUsername())
                                        .senderDisplayName(sender.getDisplayName())
                                        .content(savedMessage.getContent())
                                        .fileName(savedMessage.getFileName())
                                        .messageType(ChatMessage.MessageType
                                                        .valueOf(savedMessage.getMessageType().toString()))
                                        .timestamp(savedMessage.getTimestamp())
                                        .recalled(savedMessage.isRecalled())
                                        .build();

                        log.info(" Message saved and broadcasted: id={}, room={}, sender={}", savedMessage.getId(),
                                        roomId,
                                        sender.getUsername());
                        return response;

                } catch (Exception e) {
                        log.error(" Error processing chat message for room {}: {}", roomId, e.getMessage(), e);
                        ChatMessage error = ChatMessage.builder()
                                        .messageType(ChatMessage.MessageType.SYSTEM)
                                        .content("Error: " + e.getMessage())
                                        .timestamp(LocalDateTime.now())
                                        .build();
                        return error;
                }
        }

        /**
         * Xử lý typing indicator (đang soạn tin)
         * Client gửi: /app/typing/room/{roomId}
         * Broadcast đến: /topic/typing/room/{roomId}
         */
        @MessageMapping("/typing/room/{roomId}")
        @SendTo("/topic/typing/room/{roomId}")
        public TypingIndicator handleTypingIndicator(
                        @DestinationVariable Long roomId,
                        @Payload TypingIndicator indicator) {
                log.info("⌨️  Typing indicator received in room {}: user {} is typing={}",
                                roomId, indicator.getUserId(), indicator.isTyping());

                // Kiểm tra quyền truy cập: phòng riêng tư chỉ thành viên mới có thể gửi typing
                try {
                        if (indicator == null || indicator.getUserId() == null) {
                                return null;
                        }
                        var roomOpt = chatRoomService.getRoomById(roomId);
                        if (roomOpt.isEmpty()) {
                                log.warn("Typing: room {} not found", roomId);
                                return null;
                        }
                        var room = roomOpt.get();
                        if (room.isPrivate() && !roomMemberService.isRoomMember(roomId, indicator.getUserId())) {
                                log.warn("User {} tried to send typing indicator to private room {} but is not a member",
                                                indicator.getUserId(), roomId);
                                return null;
                        }

                        indicator.setTimestamp(LocalDateTime.now());
                        return indicator;
                } catch (Exception e) {
                        log.error("Error handling typing indicator: {}", e.getMessage(), e);
                        return null;
                }
        }

        /**
         * Xử lý lệnh thu hồi tin nhắn riêng tư
         * Client gửi: /app/private/recall
         * Gửi đến: /user/{recipientId}/queue/recall
         */
        @MessageMapping("/private/recall")
        public void handlePrivateMessageRecall(@Payload RecallMessage recallMessage) {
                log.info("🔙 Recalling private message {} by user {}", recallMessage.getMessageId(),
                                recallMessage.getUserId());

                try {
                        Message message = messageRepository.findByIdWithRoomAndSender(recallMessage.getMessageId())
                                        .orElseThrow(() -> new RuntimeException("Message not found"));

                        // Kiểm tra authorization - chỉ người gửi mới có thể thu hồi
                        if (!message.getSender().getId().equals(recallMessage.getUserId())) {
                                log.warn("❌ Unauthorized recall: user {} tried to recall message from {}",
                                                recallMessage.getUserId(), message.getSender().getId());
                                throw new RuntimeException("Unauthorized");
                        }

                        // Kiểm tra thời gian - chỉ thu hồi trong 2 phút
                        java.time.LocalDateTime messageTime = message.getTimestamp();
                        java.time.LocalDateTime currentTime = java.time.LocalDateTime.now();
                        long diffInSeconds = java.time.temporal.ChronoUnit.SECONDS.between(messageTime, currentTime);

                        if (diffInSeconds > 120) {
                                log.warn("❌ Message too old to recall: {} seconds", diffInSeconds);
                                throw new RuntimeException("Message too old to recall");
                        }

                        // Đánh dấu tin nhắn đã thu hồi trong database
                        message.setRecalled(true);

                        // Lấy thông tin người thu hồi từ database
                        User recalledByUser = userService.getUserByIdEntity(recallMessage.getUserId())
                                        .orElse(null);

                        // Lưu trữ thông tin người thu hồi
                        message.setRecalledByUserId(recallMessage.getUserId());
                        if (recalledByUser == null) {
                                log.warn("⚠️ User who recalled message not found: {}", recallMessage.getUserId());
                                message.setRecalledByUsername("Unknown");
                                message.setRecalledByDisplayName("Unknown");
                        } else {
                                message.setRecalledByUsername(recalledByUser.getUsername());
                                message.setRecalledByDisplayName(recalledByUser.getDisplayName() != null
                                                ? recalledByUser.getDisplayName()
                                                : recalledByUser.getUsername());
                        }

                        messageService.saveMessage(message);

                        // Lấy thông tin người gửi TIN NHẮN GỐC (không phải người thu hồi)
                        User originalSender = message.getSender();

                        RecallResponse response = RecallResponse.builder()
                                        .id(message.getId())
                                        .messageId(message.getId())
                                        .senderId(originalSender.getId())
                                        .senderUsername(originalSender.getUsername())
                                        .senderDisplayName(originalSender.getDisplayName() != null
                                                        ? originalSender.getDisplayName()
                                                        : originalSender.getUsername())
                                        .content("Message recalled")
                                        .recalled(true)
                                        .timestamp(message.getTimestamp().toString())
                                        .forRecaller(false) // Private chat không phân biệt
                                        .build();

                        // Tìm recipient từ private room
                        Long recipientId = null;
                        if (message.getRecipientId() != null) {
                                recipientId = message.getRecipientId();
                        } else {
                                // Nếu recipientId null, tìm người dùng khác trong phòng
                                var room = message.getRoom();
                                if (room != null) {
                                        var members = roomMemberService.getRoomMembers(room.getId());
                                        for (var member : members) {
                                                if (!member.getUser().getId().equals(recallMessage.getUserId())) {
                                                        recipientId = member.getUser().getId();
                                                        break;
                                                }
                                        }
                                }
                        }

                        // Gửi recall event cho người nhận - PHẢI DÙNG USERNAME, không phải userId
                        if (recipientId != null) {
                                // Lấy thông tin recipient để lấy username
                                User recipientUser = userService.getUserByIdEntity(recipientId).orElse(null);
                                if (recipientUser != null) {
                                        log.info("📨 Broadcasting recall to recipient {} (username: {}) for message {}",
                                                        recipientId, recipientUser.getUsername(), message.getId());
                                        messagingTemplate.convertAndSendToUser(
                                                        recipientUser.getUsername(), // ✅ FIX: Dùng username thay vì
                                                                                     // recipientId
                                                        "/queue/recall",
                                                        response);
                                } else {
                                        log.warn("⚠️ Recipient {} not found, cannot send recall notification",
                                                        recipientId);
                                }
                        }

                        // Gửi recall event cho người gửi (confirmation) - PHẢI DÙNG USERNAME
                        User senderUser = userService.getUserByIdEntity(recallMessage.getUserId()).orElse(null);
                        if (senderUser != null) {
                                log.info("📨 Broadcasting recall confirmation to sender {} (username: {}) for message {}",
                                                recallMessage.getUserId(), senderUser.getUsername(), message.getId());
                                messagingTemplate.convertAndSendToUser(
                                                senderUser.getUsername(), // ✅ FIX: Dùng username thay vì userId
                                                "/queue/recall",
                                                response);
                        }

                        log.info(" Private message recalled: id={}, sender={}", message.getId(),
                                        recallMessage.getUserId());

                } catch (Exception e) {
                        log.error("❌ Error recalling private message: {}", e.getMessage(), e);
                        // Gửi error message cho user
                        ChatMessage error = ChatMessage.builder()
                                        .messageType(ChatMessage.MessageType.SYSTEM)
                                        .content("Error recalling message: " + e.getMessage())
                                        .timestamp(LocalDateTime.now())
                                        .recalled(false)
                                        .build();

                        try {
                                messagingTemplate.convertAndSendToUser(
                                                recallMessage.getUserId().toString(),
                                                "/queue/errors",
                                                error);
                        } catch (Exception sendError) {
                                log.error("❌ Error sending recall error response: {}", sendError.getMessage());
                        }
                }
        }

        /**
         * Xử lý lệnh thu hồi tin nhắn
         * Client gửi: /app/recall/room/{roomId}
         * Broadcast đến: /topic/room/{roomId} (same channel as chat messages)
         */
        @MessageMapping("/recall/room/{roomId}")
        public void handleRecallMessage(
                        @DestinationVariable Long roomId,
                        @Payload RecallMessage recallMessage) {
                log.info("🔙 Recalling message {} in room {}", recallMessage.getMessageId(), roomId);

                try {
                        Message message = messageRepository.findByIdWithRoomAndSender(recallMessage.getMessageId())
                                        .orElseThrow(() -> new RuntimeException("Message not found"));

                        // Kiểm tra quyền truy cập: chỉ thành viên mới có thể thao tác trên các phòng
                        // riêng tư
                        var room = message.getRoom();
                        if (room != null && room.isPrivate()
                                        && !roomMemberService.isRoomMember(room.getId(), recallMessage.getUserId())) {
                                log.warn("User {} tried to recall in private room {} but is not a member",
                                                recallMessage.getUserId(), room != null ? room.getId() : null);
                                throw new RuntimeException("Unauthorized");
                        }

                        // Kiểm tra authorization - chỉ người gửi mới có thể thu hồi
                        if (!message.getSender().getId().equals(recallMessage.getUserId())) {
                                log.warn("❌ Unauthorized recall: user {} tried to recall message from {}",
                                                recallMessage.getUserId(), message.getSender().getId());
                                throw new RuntimeException("Unauthorized");
                        }

                        // Kiểm tra thời gian - chỉ thu hồi trong 2 phút
                        java.time.LocalDateTime messageTime = message.getTimestamp();
                        java.time.LocalDateTime currentTime = java.time.LocalDateTime.now();
                        long diffInSeconds = java.time.temporal.ChronoUnit.SECONDS.between(messageTime, currentTime);

                        if (diffInSeconds > 120) {
                                log.warn("❌ Message too old to recall: {} seconds", diffInSeconds);
                                throw new RuntimeException("Message too old to recall");
                        }

                        // Đánh dấu tin nhắn đã thu hồi trong database
                        message.setRecalled(true);

                        // Lấy thông tin người thu hồi từ database
                        User recalledByUser = userService.getUserByIdEntity(recallMessage.getUserId())
                                        .orElse(null);

                        // Lưu trữ thông tin người thu hồi
                        message.setRecalledByUserId(recallMessage.getUserId());
                        if (recalledByUser == null) {
                                log.warn("⚠️ User who recalled message not found: {}", recallMessage.getUserId());
                                message.setRecalledByUsername("Unknown");
                                message.setRecalledByDisplayName("Unknown");
                        } else {
                                message.setRecalledByUsername(recalledByUser.getUsername());
                                message.setRecalledByDisplayName(recalledByUser.getDisplayName() != null
                                                ? recalledByUser.getDisplayName()
                                                : recalledByUser.getUsername());
                        }

                        messageService.saveMessage(message);

                        // Lấy thông tin người gửi TIN NHẮN GỐC (không phải người thu hồi)
                        User originalSender = message.getSender();

                        RecallResponse response = RecallResponse.builder()
                                        .id(message.getId())
                                        .messageId(message.getId())
                                        .roomId(roomId)
                                        .senderId(originalSender.getId())
                                        .senderUsername(originalSender.getUsername())
                                        .senderDisplayName(originalSender.getDisplayName() != null
                                                        ? originalSender.getDisplayName()
                                                        : originalSender.getUsername())
                                        .messageType("TEXT")
                                        .content("Message recalled")
                                        .recalled(true)
                                        .timestamp(message.getTimestamp().toString()) // Convert LocalDateTime to String
                                        .forRecaller(false) // Đây là event cho những người khác, không phải người thu
                                                            // hồi
                                        .build();

                        // Broadcast recall event tới tất cả thành viên trong phòng (ngoại trừ người thu
                        // hồi)
                        log.info(" Broadcasting recall to /topic/recall/room/{} with original message id={}", roomId,
                                        message.getId());
                        messagingTemplate.convertAndSend(
                                        "/topic/recall/room/" + roomId,
                                        response);

                        // Gửi event riêng cho người thu hồi (simple confirmation, no notification)
                        RecallResponse responseForRecaller = RecallResponse.builder()
                                        .id(message.getId())
                                        .messageId(message.getId())
                                        .roomId(roomId)
                                        .senderId(originalSender.getId())
                                        .senderUsername(originalSender.getUsername())
                                        .senderDisplayName(originalSender.getDisplayName() != null
                                                        ? originalSender.getDisplayName()
                                                        : originalSender.getUsername())
                                        .messageType("TEXT")
                                        .content("Message recalled")
                                        .recalled(true)
                                        .timestamp(message.getTimestamp().toString())
                                        .forRecaller(true) // Đánh dấu đây là event cho người thu hồi
                                        .build();

                        // ✅ FIX: Dùng username thay vì userId
                        if (recalledByUser != null) {
                                log.info("📨 Sending confirmation recall to recaller {} (username: {})",
                                                recallMessage.getUserId(), recalledByUser.getUsername());
                                messagingTemplate.convertAndSendToUser(
                                                recalledByUser.getUsername(), // ✅ FIX: Dùng username
                                                "/queue/recall",
                                                responseForRecaller);
                        }

                        log.info(" Message recalled and broadcasted to all room members: id={}, recalled={}",
                                        message.getId(), response.isRecalled());

                } catch (Exception e) {
                        log.error("❌ Error recalling message: {}", e.getMessage(), e);
                        // Gửi error message về cho user người gửi recall request
                        ChatMessage error = ChatMessage.builder()
                                        .messageType(ChatMessage.MessageType.SYSTEM)
                                        .content("Error recalling message: " + e.getMessage())
                                        .timestamp(LocalDateTime.now())
                                        .recalled(false)
                                        .build();

                        try {
                                // Gửi error chỉ cho user gửi request recall
                                messagingTemplate.convertAndSendToUser(
                                                recallMessage.getUserId().toString(),
                                                "/queue/errors",
                                                error);
                        } catch (Exception sendError) {
                                log.error("❌ Error sending recall error response: {}", sendError.getMessage());
                        }
                }
        }

        /**
         * Xử lý typing indicator cho private messages
         * Client gửi: /app/private-typing/{recipientId}
         * Gửi đến: /user/{recipientId}/queue/typing
         */
        @MessageMapping("/private-typing/{recipientId}")
        public void handlePrivateTypingIndicator(
                        @DestinationVariable Long recipientId,
                        @Payload TypingIndicator indicator) {
                log.info("⌨️  Private typing indicator from user {} to user {}: isTyping={}",
                                indicator.getUserId(), recipientId, indicator.isTyping());

                try {
                        if (indicator == null || indicator.getUserId() == null) {
                                log.warn("Invalid typing indicator payload");
                                return;
                        }

                        User user = userService.getUserByIdEntity(indicator.getUserId())
                                        .orElseThrow(() -> new RuntimeException(
                                                        "User not found: " + indicator.getUserId()));

                        User recipient = userService.getUserByIdEntity(recipientId)
                                        .orElseThrow(() -> new RuntimeException("Recipient not found: " + recipientId));

                        indicator.setTimestamp(LocalDateTime.now());

                        // Send typing indicator to recipient
                        messagingTemplate.convertAndSendToUser(
                                        recipientId.toString(),
                                        "/queue/typing",
                                        indicator);

                        log.debug(" Private typing indicator sent from {} to {}", indicator.getUserId(), recipientId);

                } catch (Exception e) {
                        log.error("Error handling private typing indicator: {}", e.getMessage(), e);
                }
        }

        /**
         * Xử lý thay đổi trạng thái online/offline
         * Client gửi: /app/status/change
         * Broadcast đến: /topic/user-status
         * SECURITY: Chỉ user hiện tại mới được thay đổi status của chính mình
         */
        @MessageMapping("/status/change")
        @SendTo("/topic/user-status")
        public UserStatusMessage handleStatusChange(@Payload UserStatusMessage statusMessage,
                        Authentication authentication) {
                // 🔒 SECURITY CHECK: Verify user can only change their own status
                if (authentication == null || authentication.getName() == null) {
                        log.warn("❌ SECURITY: Unauthorized status change attempt - no authentication");
                        return null;
                }

                String authenticatedUsername = authentication.getName();
                User authenticatedUser = userService.getUserByUsernameEntity(authenticatedUsername)
                                .orElse(null);

                if (authenticatedUser == null) {
                        log.warn("❌ SECURITY: Authenticated user not found: {}", authenticatedUsername);
                        return null;
                }

                // Check if user is trying to change someone else's status
                if (!authenticatedUser.getId().equals(statusMessage.getUserId())) {
                        log.warn("❌ SECURITY VIOLATION: User {} attempted to change status for user {}",
                                        authenticatedUser.getId(), statusMessage.getUserId());
                        return null;
                }

                log.info("✅ SECURITY: User {} authorized to change their status", authenticatedUser.getId());
                log.info("User {} changed online visibility to {}", statusMessage.getUserId(),
                                statusMessage.getIsOnline());

                try {
                        User user = userService.getUserByIdEntity(statusMessage.getUserId())
                                        .orElseThrow(() -> new RuntimeException("User not found"));

                        // Cập nhật trạng thái online/offline dựa trên isOnline
                        if (statusMessage.getIsOnline() != null) {
                                if (statusMessage.getIsOnline()) {
                                        // User is online
                                        user.setStatus(User.Status.ONLINE);
                                        user.setLastHeartbeat(LocalDateTime.now());
                                        log.info("User {} is now ONLINE", user.getId());
                                } else {
                                        // User is offline (logout)
                                        user.setStatus(User.Status.OFFLINE);
                                        log.info("User {} is now OFFLINE", user.getId());
                                }
                        }

                        userService.saveUserEntity(user);

                        statusMessage.setTimestamp(LocalDateTime.now());
                        statusMessage.setUsername(user.getUsername());
                        statusMessage.setDisplayName(user.getDisplayName());
                        statusMessage.setStatus(user.getStatus());

                        log.info("User status message updated: id={}, status={}, showOnlineStatus={}",
                                        statusMessage.getUserId(),
                                        user.getStatus(), user.getShowOnlineStatus());
                        return statusMessage;

                } catch (Exception e) {
                        log.error("Error changing user status: {}", e.getMessage(), e);
                        return null;
                }
        }

        /**
         * Xử lý heartbeat từ client
         * Client gửi heartbeat mỗi 30 giây để confirm user vẫn online
         * Nếu không nhận heartbeat trong 2 phút → set OFFLINE
         */
        @MessageMapping("/heartbeat")
        public void handleHeartbeat(@Payload String userId) {
                try {
                        Long id = Long.parseLong(userId);
                        User user = userService.getUserByIdEntity(id)
                                        .orElseThrow(() -> new RuntimeException("User not found"));

                        // Cập nhật lastHeartbeat
                        user.setLastHeartbeat(LocalDateTime.now());
                        user.setLastActivity(LocalDateTime.now());

                        // Nếu user đang OFFLINE nhưng vẫn gửi heartbeat → set lại ONLINE
                        if (user.getStatus() == User.Status.OFFLINE) {
                                user.setStatus(User.Status.ONLINE);
                                log.info("User {} came back online", id);

                                // Broadcast status change
                                UserStatusMessage statusMessage = UserStatusMessage.builder()
                                                .userId(id)
                                                .username(user.getUsername())
                                                .displayName(user.getDisplayName())
                                                .status(User.Status.ONLINE)
                                                .isOnline(true)
                                                .timestamp(LocalDateTime.now())
                                                .build();
                                messagingTemplate.convertAndSend("/topic/user-status", statusMessage);
                        }

                        userService.saveUserEntity(user);
                        log.debug("❤️ Heartbeat received from user {}", id);

                } catch (Exception e) {
                        log.error("Error handling heartbeat: {}", e.getMessage());
                }
        }

        /**
         * Endpoint để register userId cho current session
         * Gọi từ client sau khi kết nối WebSocket thành công
         */
        @MessageMapping("/register-session")
        public void handleSessionRegistration(@Payload String userId) {
                try {
                        Long id = Long.parseLong(userId);
                        log.info("Registering user {} to current session", id);

                        // Cập nhật user status thành ONLINE
                        User user = userService.getUserByIdEntity(id)
                                        .orElseThrow(() -> new RuntimeException("User not found"));

                        user.setStatus(User.Status.ONLINE);
                        user.setLastHeartbeat(LocalDateTime.now());
                        user.setLastActivity(LocalDateTime.now());
                        userService.saveUserEntity(user);

                        log.info(" User {} registered and set to ONLINE", id);

                        // Broadcast ONLINE status to all clients
                        UserStatusMessage statusMessage = UserStatusMessage.builder()
                                        .userId(id)
                                        .username(user.getUsername())
                                        .displayName(user.getDisplayName())
                                        .status(User.Status.ONLINE)
                                        .isOnline(true)
                                        .timestamp(LocalDateTime.now())
                                        .build();

                        log.info(" Broadcasting ONLINE status for user {}", id);
                        messagingTemplate.convertAndSend("/topic/user-status", statusMessage);

                } catch (Exception e) {
                        log.error("Error registering session: {}", e.getMessage());
                }
        }

        /**
         * 🔒 Xử lý tin nhắn riêng tư giữa hai người dùng
         * Client gửi message tới: /app/private/{recipientId}
         * Gửi đến: /user/{recipientUsername}/queue/messages
         */
        @MessageMapping("/private/{recipientId}")
        public void handlePrivateMessage(
                        @DestinationVariable Long recipientId,
                        @Payload ChatMessage chatMessage) {
                log.info("═══════════════════════════════════════════════════════════");
                log.info("🔵 PRIVATE MESSAGE HANDLER CALLED ✓");
                log.info("═══════════════════════════════════════════════════════════");
                log.info("👤 Sender ID: {}", chatMessage.getSenderId());
                log.info("📮 Recipient ID: {}", recipientId);
                log.info("💬 Content: {}", chatMessage.getContent());
                log.info("⏰ Timestamp: {}", chatMessage.getTimestamp());
                log.info("═══════════════════════════════════════════════════════════");

                try {
                        if (chatMessage.getContent() == null || chatMessage.getContent().isBlank()) {
                                log.warn("⚠️ Empty private message received");
                                return;
                        }

                        // Lấy thông tin người gửi
                        User sender = userService.getUserByIdEntity(chatMessage.getSenderId()).orElse(null);
                        if (sender == null) {
                                log.error("❌ Sender not found: {}", chatMessage.getSenderId());
                                return;
                        }

                        // Lấy thông tin người nhận
                        User recipient = userService.getUserByIdEntity(recipientId).orElse(null);
                        if (recipient == null) {
                                log.error("❌ Recipient not found: {}", recipientId);
                                return;
                        }

                        // 💾 LƯU TIN NHẮN VÀO DATABASE
                        // Tìm hoặc tạo virtual room cho 2 người này
                        java.util.Optional<ChatRoom> existingRoom = chatRoomService.getPrivateRoomBetweenUsers(
                                        chatMessage.getSenderId(), recipientId);

                        ChatRoom virtualRoom;
                        if (existingRoom.isPresent()) {
                                virtualRoom = existingRoom.get();
                                log.info("✅ Using existing private room: {}", virtualRoom.getId());
                        } else {
                                // Tạo room riêng tư cho 2 người
                                String virtualRoomName = String.format("PRIVATE_%d_%d",
                                                Math.min(chatMessage.getSenderId(), recipientId),
                                                Math.max(chatMessage.getSenderId(), recipientId));

                                virtualRoom = chatRoomService.createRoom(
                                                virtualRoomName,
                                                String.format("Private chat between %s and %s",
                                                                sender.getUsername(), recipient.getUsername()),
                                                chatMessage.getSenderId(),
                                                true);

                                // Add recipient as member
                                com.example.demo.entity.RoomMember recipientMember = com.example.demo.entity.RoomMember
                                                .builder()
                                                .room(virtualRoom)
                                                .user(recipient)
                                                .role(com.example.demo.entity.RoomMember.Role.MEMBER)
                                                .build();
                                roomMemberService.saveMember(recipientMember);
                                log.info("✅ Created private room: {}", virtualRoom.getId());
                        }

                        // Lưu message vào DB
                        Message savedMessage = messageService.sendMessage(
                                        virtualRoom.getId(),
                                        chatMessage.getSenderId(),
                                        chatMessage.getContent(),
                                        Message.MessageType.TEXT,
                                        recipientId);

                        log.info("💾 Message saved to DB: id={}, roomId={}", savedMessage.getId(), virtualRoom.getId());

                        // Chuẩn bị tin nhắn để gửi
                        ChatMessage response = ChatMessage.builder()
                                        .id(savedMessage.getId())
                                        .senderId(sender.getId())
                                        .senderUsername(sender.getUsername())
                                        .senderDisplayName(sender.getDisplayName())
                                        .recipientId(recipient.getId())
                                        .content(chatMessage.getContent())
                                        .messageType(ChatMessage.MessageType.TEXT)
                                        .timestamp(savedMessage.getTimestamp())
                                        .build();

                        // Gửi cho người nhận
                        log.info("📤 SENDING to recipient: {} (ID: {})", recipient.getUsername(), recipientId);
                        log.info("  → Method 1: /user/{}/queue/messages (STOMP user queue)", recipient.getUsername());
                        log.info("  → Method 2: /topic/private/{} (Topic fallback)", recipientId);
                        try {
                                messagingTemplate.convertAndSendToUser(
                                                recipient.getUsername(),
                                                "/queue/messages",
                                                response);
                                log.info("✓ Message sent via user queue");
                        } catch (Exception e) {
                                log.error("❌ Failed via user queue: {}", e.getMessage());
                        }

                        // Also send via topic as fallback
                        try {
                                messagingTemplate.convertAndSend("/topic/private/" + recipientId, response);
                                log.info("✓ Message sent via topic");
                        } catch (Exception e) {
                                log.error("❌ Failed via topic: {}", e.getMessage());
                        }

                        // Gửi echo-back cho người gửi (xác nhận tin nhắn đã gửi)
                        log.info("📤 SENDING ECHO to sender: {} (ID: {})", sender.getUsername(),
                                        chatMessage.getSenderId());
                        log.info("  → Method 1: /user/{}/queue/messages (STOMP user queue)", sender.getUsername());
                        log.info("  → Method 2: /topic/private/{} (Topic fallback)", chatMessage.getSenderId());
                        try {
                                messagingTemplate.convertAndSendToUser(
                                                sender.getUsername(),
                                                "/queue/messages",
                                                response);
                                log.info("✓ Echo sent via user queue");
                        } catch (Exception e) {
                                log.error("❌ Failed via user queue: {}", e.getMessage());
                        }

                        // Also send via topic as fallback
                        try {
                                messagingTemplate.convertAndSend("/topic/private/" + chatMessage.getSenderId(),
                                                response);
                                log.info("✓ Echo sent via topic");
                        } catch (Exception e) {
                                log.error("❌ Failed via topic: {}", e.getMessage());
                        }

                        log.info("✅ Private message delivered successfully");

                } catch (Exception e) {
                        log.error("❌ Error processing private message: {}", e.getMessage(), e);
                }
        }

        @EventListener
        public void handleMessageSentEvent(MessageSentEvent event) {
                Message message = event.getMessage();
                log.debug("📡 Broadcasting message from REST API: {}", message.getId());

                try {
                        // Get sender info
                        User sender = userService.getUserByIdEntity(message.getSender().getId()).orElse(null);
                        if (sender == null) {
                                log.error("❌ Sender not found for message: {}", message.getId());
                                return;
                        }

                        // Create response message
                        ChatMessage response = ChatMessage.builder()
                                        .id(message.getId())
                                        .roomId(message.getRoom().getId())
                                        .senderId(sender.getId())
                                        .senderUsername(sender.getUsername())
                                        .senderDisplayName(sender.getDisplayName())
                                        .content(message.getContent())
                                        .fileName(message.getFileName()) // 📎 INCLUDE fileName so file messages display
                                                                         // correctly
                                        .messageType(ChatMessage.MessageType
                                                        .valueOf(message.getMessageType().toString()))
                                        .timestamp(message.getTimestamp())
                                        .recipientId(message.getRecipientId()) // 📨 Include recipientId for private
                                                                               // messages
                                        .build();

                        // Check if this is a private message (has recipientId)
                        if (message.getRecipientId() != null) {
                                // This is a private message - send to both sender and recipient
                                log.info("📨 Broadcasting private file message to sender {} and recipient {}",
                                                sender.getId(), message.getRecipientId());

                                // Get recipient info
                                User recipient = userService.getUserByIdEntity(message.getRecipientId()).orElse(null);
                                if (recipient != null) {
                                        // Send to recipient via user queue
                                        messagingTemplate.convertAndSendToUser(
                                                        recipient.getUsername(),
                                                        "/queue/messages",
                                                        response);
                                        log.info("✓ Private message sent to recipient {} via user queue",
                                                        recipient.getUsername());

                                        // Also send via topic fallback
                                        messagingTemplate.convertAndSend("/topic/private/" + message.getRecipientId(),
                                                        response);
                                }

                                // Send echo to sender via user queue
                                messagingTemplate.convertAndSendToUser(
                                                sender.getUsername(),
                                                "/queue/messages",
                                                response);
                                log.info("✓ Private message echo sent to sender {} via user queue",
                                                sender.getUsername());

                                // Also send via topic fallback
                                messagingTemplate.convertAndSend("/topic/private/" + sender.getId(), response);
                        } else {
                                // Regular room message - broadcast to room topic
                                messagingTemplate.convertAndSend("/topic/room/" + message.getRoom().getId(), response);
                        }
                } catch (Exception e) {
                        log.error("❌ Error broadcasting message event: {}", e.getMessage(), e);
                }
        }
}
