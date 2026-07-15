package com.example.demo.controller;

import com.example.demo.dto.MessageDto;
import com.example.demo.dto.ErrorResponse;
import com.example.demo.entity.Message;
import com.example.demo.service.MessageService;
import com.example.demo.service.UserService;
import com.example.demo.service.MessageReadStatusService;
import com.example.demo.service.MessageReactionService;
import com.example.demo.websocket.ReadReceipt;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
@Slf4j
@RequestMapping("/api/messages")
public class MessageController {

    private final MessageService messageService;
    private final UserService userService;
    private final MessageReadStatusService messageReadStatusService;
    private final MessageReactionService messageReactionService;
    private final SimpMessagingTemplate messagingTemplate;

    @PostMapping
    public ResponseEntity<MessageDto> sendMessage(@RequestBody MessageDto request,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long senderId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            Message message = messageService.sendMessage(request.getRoomId(), senderId, request.getContent(),
                    request.getMessageType(), request.getFileName(), null);
            return ResponseEntity.ok(convertToDto(message));
        } catch (IllegalArgumentException e) {
            log.warn("Failed to send message: {}", e.getMessage());
            return ResponseEntity.status(403).body(null);
        }
    }

    @PostMapping("/upload")
    public ResponseEntity<MessageDto> sendFileMessage(
            @RequestParam("file") MultipartFile file,
            @RequestParam("roomId") Long roomId,
            @RequestParam(value = "recipientId", required = false) Long recipientId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long senderId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            // Save file and get URL
            String fileUrl = saveFile(file);

            // Determine message type
            Message.MessageType messageType = determineMessageType(file);

            // Send message with file URL as content
            Message message = messageService.sendMessage(roomId, senderId, fileUrl, messageType,
                    file.getOriginalFilename(), recipientId);
            return ResponseEntity.ok(convertToDto(message));
        } catch (IllegalArgumentException e) {
            log.warn("Failed to send file message: {}", e.getMessage());
            return ResponseEntity.status(403).body(null);
        } catch (IOException e) {
            log.error("Failed to save file", e);
            return ResponseEntity.status(500).body(null);
        }
    }

    @GetMapping("/room/{roomId}")
    public ResponseEntity<List<MessageDto>> getMessages(@PathVariable Long roomId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            List<MessageDto> messages = messageService.getMessagesByRoom(roomId, userId).stream()
                    .map(msg -> convertToDto(msg, userId))
                    .collect(Collectors.toList());
            return ResponseEntity.ok(messages);
        } catch (IllegalArgumentException e) {
            log.warn("Access denied to room {}: {}", roomId, e.getMessage());
            return ResponseEntity.status(403).body(List.of());
        }
    }

    /**
     * 📎 Upload file for private message
     * URL: POST /api/messages/private/upload?recipientId={recipientId}
     */
    @PostMapping("/private/upload")
    public ResponseEntity<MessageDto> sendPrivateFileMessage(
            @RequestParam("file") MultipartFile file,
            @RequestParam("recipientId") Long recipientId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long senderId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            // Verify recipient exists
            userService.getUserByIdEntity(recipientId)
                    .orElseThrow(() -> new RuntimeException("Recipient not found"));

            // Save file and get URL
            String fileUrl = saveFile(file);

            // Determine message type
            Message.MessageType messageType = determineMessageType(file);

            // Find or create private room
            Long roomId = messageService.getOrCreatePrivateRoomId(senderId, recipientId);

            // Send message with file URL as content
            Message message = messageService.sendMessage(roomId, senderId, fileUrl, messageType,
                    file.getOriginalFilename(), recipientId);

            log.info("📎 Private file uploaded: sender={}, recipient={}, file={}",
                    senderId, recipientId, file.getOriginalFilename());

            return ResponseEntity.ok(convertToDto(message));
        } catch (IllegalArgumentException e) {
            log.warn("Failed to send private file message: {}", e.getMessage());
            return ResponseEntity.status(403).body(null);
        } catch (IOException e) {
            log.error("Failed to save private file", e);
            return ResponseEntity.status(500).body(null);
        }
    }

    @GetMapping("/private/{recipientId}")
    public ResponseEntity<List<MessageDto>> getPrivateMessages(@PathVariable Long recipientId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long senderId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            // 🔒 Verify recipient exists
            userService.getUserByIdEntity(recipientId)
                    .orElseThrow(() -> new RuntimeException("Recipient not found"));

            // 📨 Get private messages between sender and recipient
            List<MessageDto> messages = messageService.getPrivateMessages(senderId, recipientId).stream()
                    .map(msg -> convertToDto(msg, senderId))
                    .collect(Collectors.toList());

            log.info(" Retrieved {} private messages between user {} and {}",
                    messages.size(), senderId, recipientId);
            return ResponseEntity.ok(messages);
        } catch (Exception e) {
            log.error("❌ Error getting private messages: {}", e.getMessage());
            return ResponseEntity.status(403).body(List.of());
        }
    }

    @GetMapping("/room/{roomId}/after/{lastMessageId}")
    public ResponseEntity<List<MessageDto>> getMessagesAfter(@PathVariable Long roomId,
            @PathVariable Long lastMessageId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            List<MessageDto> messages = messageService.getMessagesAfter(roomId, lastMessageId, userId).stream()
                    .map(msg -> convertToDto(msg, userId))
                    .collect(Collectors.toList());
            return ResponseEntity.ok(messages);
        } catch (IllegalArgumentException e) {
            log.warn("Access denied to room {}: {}", roomId, e.getMessage());
            return ResponseEntity.status(403).body(List.of());
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<MessageDto> getMessageById(@PathVariable Long id) {
        Message message = messageService.getMessageById(id)
                .orElseThrow(() -> new RuntimeException("Message not found"));
        return ResponseEntity.ok(convertToDto(message));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteMessage(@PathVariable Long id) {
        messageService.deleteMessage(id);
        return ResponseEntity.ok("Message deleted successfully");
    }

    @PutMapping("/{id}/recall")
    public ResponseEntity<?> recallMessage(@PathVariable Long id, Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            Message message = messageService.getMessageById(id)
                    .orElseThrow(() -> new RuntimeException("Message not found"));

            // Kiểm tra quyền - chỉ người gửi mới được thu hồi
            if (!message.getSender().getId().equals(userId)) {
                return ResponseEntity.status(403).body(
                        new ErrorResponse("Bạn chỉ có thể thu hồi tin nhắn của mình", 403));
            }

            // Kiểm tra thời gian - chỉ thu hồi trong 2 phút
            LocalDateTime messageTime = message.getTimestamp();
            LocalDateTime currentTime = LocalDateTime.now();
            long diffInSeconds = ChronoUnit.SECONDS.between(messageTime, currentTime);

            if (diffInSeconds > 120) {
                return ResponseEntity.status(400).body(
                        new ErrorResponse("Chỉ có thể thu hồi tin nhắn trong vòng 2 phút", 400));
            }

            // Kiểm tra xem tin nhắn đã bị thu hồi chưa
            if (message.isRecalled()) {
                return ResponseEntity.status(400).body(
                        new ErrorResponse("Tin nhắn đã được thu hồi rồi", 400));
            }

            message.setRecalled(true);
            Message updated = messageService.saveMessage(message);

            // Broadcast recall event via WebSocket
            Long roomId = message.getRoom().getId();
            Long recipientId = message.getRecipientId();

            // Debug logging to verify recipientId for private messages
            log.info("═══════════════════════════════════════════════════════════");
            log.info("🔍 DEBUG RECALL: message id={}", id);
            log.info("🔍 DEBUG RECALL: recipientId from message={}", recipientId);
            log.info("🔍 DEBUG RECALL: roomId={}", roomId);
            log.info("🔍 DEBUG RECALL: senderId={}, senderUsername={}", userId, username);
            log.info("═══════════════════════════════════════════════════════════");

            // Use the same RecallResponse format as WebSocket handler for consistency
            com.example.demo.websocket.RecallResponse recallResponse = com.example.demo.websocket.RecallResponse
                    .builder()
                    .id(message.getId())
                    .messageId(message.getId()) // Client expects messageId field
                    .roomId(roomId)
                    .senderId(message.getSender().getId())
                    .senderUsername(message.getSender().getUsername())
                    .senderDisplayName(message.getSender().getDisplayName() != null
                            ? message.getSender().getDisplayName()
                            : message.getSender().getUsername())
                    .content("Message recalled")
                    .recalled(true)
                    .timestamp(LocalDateTime.now().toString())
                    .forRecaller(false)
                    .build();

            // Check if this is a private message (has recipientId)
            if (recipientId != null) {
                // Get recipient user to get username (Spring STOMP requires username for user
                // destinations)
                var recipientUser = userService.getUserByIdEntity(recipientId)
                        .orElseThrow(() -> new RuntimeException("Recipient not found"));

                // Private message - send to recipient via BOTH user queue AND topic (fallback)
                log.info("📨 Broadcasting private recall event to recipient {} (username: {}) for message {}",
                        recipientId, recipientUser.getUsername(), id);

                // Method 1: User queue (standard STOMP way)
                messagingTemplate.convertAndSendToUser(
                        recipientUser.getUsername(),
                        "/queue/recall",
                        recallResponse);
                log.info("  ✅ Sent via /user/{}/queue/recall", recipientUser.getUsername());

                // Method 2: Topic fallback (same pattern as private messages)
                messagingTemplate.convertAndSend("/topic/private/recall/" + recipientId, recallResponse);
                log.info("  ✅ Sent via /topic/private/recall/{}", recipientId);

                // Also send confirmation to sender
                log.info("📨 Broadcasting private recall confirmation to sender {} (username: {}) for message {}",
                        userId, username, id);

                // Method 1: User queue
                messagingTemplate.convertAndSendToUser(
                        username,
                        "/queue/recall",
                        recallResponse);
                log.info("  ✅ Sent to sender via /user/{}/queue/recall", username);

                // Method 2: Topic fallback
                messagingTemplate.convertAndSend("/topic/private/recall/" + userId, recallResponse);
                log.info("  ✅ Sent to sender via /topic/private/recall/{}", userId);
            } else {
                // Room message - broadcast to room topic
                log.info("📢 Broadcasting room recall event via REST API to /topic/recall/room/{}", roomId);
                messagingTemplate.convertAndSend("/topic/recall/room/" + roomId, recallResponse);
            }

            log.info("✅ Message ed via REST API: id={}, userId={}, isPrivate={}", id, userId,
                    recipientId != null);
            return ResponseEntity.ok(convertToDto(updated));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(
                    new ErrorResponse("Lỗi server: " + e.getMessage(), 500));
        }
    }

    @PutMapping("/{id}/mark-as-read")
    public ResponseEntity<?> markMessageAsRead(@PathVariable Long id, Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            messageReadStatusService.markMessageAsRead(id, userId);
            return ResponseEntity.ok("Tin nhắn đã được đánh dấu là đã đọc");
        } catch (Exception e) {
            log.error("Error marking message as read: {}", e.getMessage());
            return ResponseEntity.status(500).body(
                    new ErrorResponse("Lỗi: " + e.getMessage(), 500));
        }
    }

    @GetMapping("/room/{roomId}/unread-count")
    public ResponseEntity<Integer> getUnreadMessageCount(@PathVariable Long roomId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            int unreadCount = messageReadStatusService.getUnreadMessageCount(roomId, userId);
            return ResponseEntity.ok(unreadCount);
        } catch (Exception e) {
            log.error("Error getting unread count: {}", e.getMessage());
            return ResponseEntity.ok(0);
        }
    }

    @GetMapping("/total-unread-count")
    public ResponseEntity<Integer> getTotalUnreadMessageCount(Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            int totalUnreadCount = messageReadStatusService.getTotalUnreadMessageCount(userId);
            return ResponseEntity.ok(totalUnreadCount);
        } catch (Exception e) {
            log.error("Error getting total unread count: {}", e.getMessage());
            return ResponseEntity.ok(0);
        }
    }

    // Get unread count for private messages with a specific friend
    @GetMapping("/private/{friendId}/unread-count")
    public ResponseEntity<Integer> getUnreadPrivateMessageCount(@PathVariable Long friendId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            // Verify friend exists
            userService.getUserByIdEntity(friendId)
                    .orElseThrow(() -> new RuntimeException("Friend not found"));

            int unreadCount = messageReadStatusService.getUnreadPrivateMessageCount(userId, friendId);
            log.debug(" Unread private messages from user {} to user {}: {}", friendId, userId, unreadCount);
            return ResponseEntity.ok(unreadCount);
        } catch (Exception e) {
            log.error("Error getting unread private message count: {}", e.getMessage());
            return ResponseEntity.ok(0);
        }
    }

    // Mark all private messages from a specific friend as read
    @PutMapping("/private/{friendId}/mark-all-as-read")
    public ResponseEntity<?> markAllPrivateMessagesAsRead(@PathVariable Long friendId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            var user = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"));
            Long userId = user.getId();

            // Verify friend exists
            userService.getUserByIdEntity(friendId)
                    .orElseThrow(() -> new RuntimeException("Friend not found"));

            // Get unread count before marking for logging
            int markedCount = messageReadStatusService.getUnreadPrivateMessageCount(userId, friendId);

            // Mark all private messages from this friend as read
            messageReadStatusService.markAllPrivateMessagesAsRead(userId, friendId);

            log.info("📨 Marked {} private messages from user {} as read for user {}", markedCount, friendId, userId);

            return ResponseEntity.ok("Tất cả tin nhắn riêng từ người dùng này đã được đánh dấu là đã đọc");
        } catch (Exception e) {
            log.error("Error marking private messages as read: {}", e.getMessage());
            return ResponseEntity.status(500).body(
                    new ErrorResponse("Lỗi: " + e.getMessage(), 500));
        }
    }

    @PutMapping("/room/{roomId}/mark-all-as-read")
    public ResponseEntity<?> markAllMessagesInRoomAsRead(@PathVariable Long roomId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            var user = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"));
            Long userId = user.getId();

            // 📊 Lấy số messages sẽ được mark trước khi update
            int markedCount = messageReadStatusService.getUnreadMessageCount(roomId, userId);

            // Đánh dấu tất cả tin nhắn trong phòng là đã đọc
            messageReadStatusService.markAllMessagesInRoomAsRead(roomId, userId);

            // Broadcast read receipt event qua WebSocket
            ReadReceipt receipt = ReadReceipt.builder()
                    .roomId(roomId)
                    .userId(userId)
                    .username(user.getUsername())
                    .displayName(user.getDisplayName())
                    .receiptType("ROOM")
                    .markedCount(markedCount)
                    .timestamp(LocalDateTime.now())
                    .build();

            messagingTemplate.convertAndSend(
                    "/topic/room/" + roomId + "/read-status",
                    receipt);

            log.info(" Broadcast read receipt to /topic/room/{}/read-status: user={}, marked={}",
                    roomId, userId, markedCount);

            return ResponseEntity.ok("Tất cả tin nhắn trong phòng đã được đánh dấu là đã đọc");
        } catch (Exception e) {
            log.error("Error marking all messages as read: {}", e.getMessage());
            return ResponseEntity.status(500).body(
                    new ErrorResponse("Lỗi: " + e.getMessage(), 500));
        }
    }

    private MessageDto convertToDto(Message message, Long userId) {
        MessageDto dto = new MessageDto();
        dto.setId(message.getId());
        dto.setRoomId(message.getRoom().getId());
        dto.setSenderId(message.getSender().getId());
        dto.setSender(userService.convertToDto(message.getSender()));
        dto.setContent(message.getContent());
        dto.setFileName(message.getFileName());
        dto.setCreatedAt(message.getTimestamp());
        dto.setMessageType(message.getMessageType());
        dto.setRecalled(message.isRecalled());

        // 🆕 Add direct fields for frontend convenience
        dto.setSenderUsername(message.getSender().getUsername());
        dto.setSenderDisplayName(message.getSender().getDisplayName());

        // 🆕 Add recalled info fields
        if (message.isRecalled()) {
            dto.setRecalledByUserId(message.getRecalledByUserId());
            dto.setRecalledByUsername(message.getRecalledByUsername());
            dto.setRecalledByDisplayName(message.getRecalledByDisplayName());
        }

        // 📨 Set recipientId from message if available (for private messages)
        if (message.getRecipientId() != null) {
            dto.setRecipientId(message.getRecipientId());
        }

        // Check if message is read by current user
        if (userId != null) {
            boolean isRead = message.getReadStatuses().stream()
                    .anyMatch(rs -> rs.getUser().getId().equals(userId));
            dto.setRead(isRead);
        }

        return dto;
    }

    private MessageDto convertToDto(Message message) {
        return convertToDto(message, null);
    }

    private String saveFile(MultipartFile file) throws IOException {
        // Determine folder based on content type
        Message.MessageType messageType = determineMessageType(file);
        String folder;
        if (messageType == Message.MessageType.IMAGE) {
            folder = "image";
        } else if (messageType == Message.MessageType.VOICE) {
            folder = "voice";
        } else {
            folder = "file";
        }

        // Create upload directory in the external uploads folder
        Path uploadPath = Paths.get("E:", "Wenchat", "uploads", folder);

        Files.createDirectories(uploadPath);

        // Generate unique filename
        String originalFilename = file.getOriginalFilename();
        String extension = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            extension = originalFilename.substring(originalFilename.lastIndexOf("."));
        }
        String filename = UUID.randomUUID().toString() + extension;

        // Save file
        Path filePath = uploadPath.resolve(filename);
        Files.write(filePath, file.getBytes());

        // Return relative URL path
        return "/uploads/" + folder + "/" + filename;
    }

    private Message.MessageType determineMessageType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null) {
            if (contentType.startsWith("image/")) {
                return Message.MessageType.IMAGE;
            }
            // 🎤 Voice message support - detect audio files
            if (contentType.startsWith("audio/")) {
                return Message.MessageType.VOICE;
            }
        }
        return Message.MessageType.FILE;
    }

    /**
     * Download file từ server
     * URL: /api/messages/download/{filePath}
     * Ví dụ: /api/messages/download/uploads/file/abc123.pdf
     */
    @GetMapping("/download/**")
    public ResponseEntity<byte[]> downloadFile(HttpServletRequest request) throws IOException {
        // Lấy path từ URL (loại bỏ /api/messages/download/)
        String requestURI = request.getRequestURI();
        String filePath = requestURI.substring("/api/messages/download/".length());

        // Đường dẫn tuyệt đối trên server
        Path fullPath = Paths.get("E:", "Wenchat").resolve(filePath);

        log.info("Downloading file: {}", fullPath.toString());

        // Kiểm tra file tồn tại
        if (!Files.exists(fullPath) || !Files.isRegularFile(fullPath)) {
            log.warn("File not found: {}", fullPath);
            return ResponseEntity.notFound().build();
        }

        // Đọc file
        byte[] fileContent = Files.readAllBytes(fullPath);

        // Lấy tên file từ path
        String filename = fullPath.getFileName().toString();

        // Trả về file với header để download
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
                .header("Content-Type", "application/octet-stream")
                .header("Content-Length", String.valueOf(fileContent.length))
                .body(fileContent);
    }

    /**
     * Export lịch sử chat của phòng ra file text
     * URL: /api/messages/export/{roomId}
     */
    @GetMapping("/export/{roomId}")
    public ResponseEntity<byte[]> exportChatHistory(@PathVariable Long roomId, Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            // Lấy tin nhắn của phòng
            List<Message> messages = messageService.getMessagesByRoom(roomId, userId);

            // Tạo nội dung file text
            StringBuilder content = new StringBuilder();
            content.append("=== LỊCH SỬ CHAT - PHÒNG ").append(roomId).append(" ===\n\n");
            content.append("Xuất vào: ").append(LocalDateTime.now()).append("\n");
            content.append("Người xuất: ").append(username).append("\n\n");
            content.append("=".repeat(50)).append("\n\n");

            for (Message msg : messages) {
                String timestamp = msg.getTimestamp().toString();
                String sender = msg.getSender().getUsername();
                String messageContent = msg.getContent();

                // Format tin nhắn
                if (msg.getMessageType() == Message.MessageType.FILE) {
                    messageContent = "[FILE] " + messageContent;
                } else if (msg.getMessageType() == Message.MessageType.IMAGE) {
                    messageContent = "[IMAGE] " + messageContent;
                }

                content.append("[").append(timestamp).append("] ")
                        .append(sender).append(": ")
                        .append(messageContent).append("\n");
            }

            content.append("\n").append("=".repeat(50)).append("\n");
            content.append("Kết thúc lịch sử chat\n");

            // Tạo tên file
            String filename = "chat_room_" + roomId + "_" + LocalDateTime.now().toString().replace(":", "-") + ".txt";

            // Convert sang byte array
            byte[] fileContent = content.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);

            // Trả về file
            return ResponseEntity.ok()
                    .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
                    .header("Content-Type", "text/plain; charset=UTF-8")
                    .header("Content-Length", String.valueOf(fileContent.length))
                    .body(fileContent);

        } catch (Exception e) {
            log.error("Error exporting chat history: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    // ==================== MESSAGE REACTIONS ENDPOINTS ====================

    /**
     * Toggle reaction on a message (add if not exists, remove if exists)
     */
    @PostMapping("/{id}/reactions")
    public ResponseEntity<?> toggleReaction(
            @PathVariable Long id,
            @RequestBody java.util.Map<String, String> request,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            String emoji = request.get("emoji");
            if (emoji == null || emoji.isEmpty()) {
                return ResponseEntity.badRequest().body(java.util.Map.of("error", "Emoji is required"));
            }

            log.info("😀 User {} toggling reaction {} on message {}", userId, emoji, id);

            // Get message to find room for broadcast
            Message message = messageService.getMessageById(id)
                    .orElseThrow(() -> new RuntimeException("Message not found"));

            // Toggle reaction using service (injected via field)
            com.example.demo.entity.MessageReaction result = messageReactionService.toggleReaction(id, userId, emoji);

            // Get user info for broadcast
            var user = userService.getUserByIdEntity(userId).orElse(null);
            String displayName = user != null && user.getDisplayName() != null ? user.getDisplayName() : username;

            // Prepare broadcast data
            java.util.Map<String, Object> reactionEvent = new java.util.HashMap<>();
            reactionEvent.put("messageId", id);
            reactionEvent.put("userId", userId);
            reactionEvent.put("username", username);
            reactionEvent.put("displayName", displayName);
            reactionEvent.put("emoji", emoji);
            reactionEvent.put("action", result != null ? "ADDED" : "REMOVED");
            reactionEvent.put("timestamp", LocalDateTime.now());

            // Broadcast to room or private chat
            Long roomId = message.getRoom() != null ? message.getRoom().getId() : null;
            Long recipientId = message.getRecipientId();
            Long senderId = message.getSender() != null ? message.getSender().getId() : null;

            log.info("😀 Reaction broadcast: roomId={}, recipientId={}, senderId={}, currentUserId={}",
                    roomId, recipientId, senderId, userId);

            if (recipientId != null) {
                // Private message - send to both users (recipient and original message sender)
                log.info(
                        "😀 Broadcasting private reaction to /topic/reactions/private/{} and /topic/reactions/private/{}",
                        recipientId, senderId);
                messagingTemplate.convertAndSend("/topic/reactions/private/" + recipientId, reactionEvent);
                // Send to the message sender as well (not just the person who reacted)
                if (senderId != null && !senderId.equals(recipientId)) {
                    messagingTemplate.convertAndSend("/topic/reactions/private/" + senderId, reactionEvent);
                }
                // Also send to the person who reacted (if different from recipient and sender)
                if (!userId.equals(recipientId) && !userId.equals(senderId)) {
                    messagingTemplate.convertAndSend("/topic/reactions/private/" + userId, reactionEvent);
                }
            } else if (roomId != null) {
                // Room message
                log.info("😀 Broadcasting room reaction to /topic/reactions/room/{}", roomId);
                messagingTemplate.convertAndSend("/topic/reactions/room/" + roomId, reactionEvent);
            }

            log.info("✅ Reaction {} {} on message {}", emoji, result != null ? "added" : "removed", id);

            return ResponseEntity.ok(java.util.Map.of(
                    "messageId", id,
                    "emoji", emoji,
                    "action", result != null ? "ADDED" : "REMOVED"));
        } catch (Exception e) {
            log.error("❌ Error toggling reaction:", e);
            return ResponseEntity.status(500).body(java.util.Map.of("error", e.getMessage()));
        }
    }

    /**
     * Remove a specific reaction
     */
    @DeleteMapping("/{id}/reactions/{emoji}")
    public ResponseEntity<?> removeReaction(
            @PathVariable Long id,
            @PathVariable String emoji,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            Long userId = userService.getUserByUsernameEntity(username)
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            log.info("❌ User {} removing reaction {} from message {}", userId, emoji, id);

            boolean removed = messageReactionService.removeReaction(id, userId, emoji);

            if (removed) {
                // Get message for broadcast
                Message message = messageService.getMessageById(id).orElse(null);
                if (message != null) {
                    var user = userService.getUserByIdEntity(userId).orElse(null);
                    String displayName = user != null && user.getDisplayName() != null ? user.getDisplayName()
                            : username;

                    java.util.Map<String, Object> reactionEvent = new java.util.HashMap<>();
                    reactionEvent.put("messageId", id);
                    reactionEvent.put("userId", userId);
                    reactionEvent.put("username", username);
                    reactionEvent.put("displayName", displayName);
                    reactionEvent.put("emoji", emoji);
                    reactionEvent.put("action", "REMOVED");
                    reactionEvent.put("timestamp", LocalDateTime.now());

                    Long roomId = message.getRoom().getId();
                    Long recipientId = message.getRecipientId();

                    if (recipientId != null) {
                        messagingTemplate.convertAndSend("/topic/reactions/private/" + recipientId, reactionEvent);
                        messagingTemplate.convertAndSend("/topic/reactions/private/" + userId, reactionEvent);
                    } else {
                        messagingTemplate.convertAndSend("/topic/reactions/room/" + roomId, reactionEvent);
                    }
                }

                return ResponseEntity.ok(java.util.Map.of("message", "Reaction removed"));
            } else {
                return ResponseEntity.status(404).body(java.util.Map.of("error", "Reaction not found"));
            }
        } catch (Exception e) {
            log.error("❌ Error removing reaction:", e);
            return ResponseEntity.status(500).body(java.util.Map.of("error", e.getMessage()));
        }
    }

    /**
     * Get all reactions for a message
     */
    @GetMapping("/{id}/reactions")
    public ResponseEntity<?> getReactions(@PathVariable Long id) {
        try {
            var reactions = messageReactionService.getReactions(id);
            return ResponseEntity.ok(reactions);
        } catch (Exception e) {
            log.error("❌ Error getting reactions:", e);
            return ResponseEntity.status(500).body(java.util.Map.of("error", e.getMessage()));
        }
    }

    /**
     * Get reaction summary (counts by emoji) for a message
     */
    @GetMapping("/{id}/reactions/summary")
    public ResponseEntity<?> getReactionSummary(@PathVariable Long id) {
        try {
            var summary = messageReactionService.getReactionSummary(id);
            return ResponseEntity.ok(summary);
        } catch (Exception e) {
            log.error("❌ Error getting reaction summary:", e);
            return ResponseEntity.status(500).body(java.util.Map.of("error", e.getMessage()));
        }
    }
}
