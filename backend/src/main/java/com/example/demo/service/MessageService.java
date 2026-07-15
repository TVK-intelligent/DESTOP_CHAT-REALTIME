package com.example.demo.service;

import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.Message;
import com.example.demo.entity.RoomMember;
import com.example.demo.entity.User;
import com.example.demo.event.MessageSentEvent;
import com.example.demo.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MessageService implements com.example.demo.service.ipml.MessageIpml {

    private final MessageRepository messageRepository;
    private final UserService userService;
    private final ChatRoomService chatRoomService;
    private final RoomMemberService roomMemberService;
    private final MessageReadStatusService messageReadStatusService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public Message sendMessage(Long roomId, Long senderId, String content, Message.MessageType messageType) {
        return sendMessage(roomId, senderId, content, messageType, null, null);
    }

    @Transactional
    public Message sendMessage(Long roomId, Long senderId, String content, Message.MessageType messageType,
            Long recipientId) {
        return sendMessage(roomId, senderId, content, messageType, null, recipientId);
    }

    @Transactional
    public Message sendMessage(Long roomId, Long senderId, String content, Message.MessageType messageType,
            String fileName, Long recipientId) {
        log.debug("Sending message to room: {}, sender: {}, type: {}, recipient: {}", roomId, senderId, messageType,
                recipientId);

        if (roomId == null || roomId <= 0) {
            throw new IllegalArgumentException("Invalid room id: " + roomId);
        }
        if (senderId == null || senderId <= 0) {
            throw new IllegalArgumentException("Invalid sender id: " + senderId);
        }
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Message content cannot be empty");
        }

        User sender = userService.getUserByIdEntity(senderId)
                .orElseThrow(() -> new IllegalArgumentException("Sender not found: " + senderId));
        ChatRoom room = chatRoomService.getRoomById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("Room not found: " + roomId));

        // Nếu phòng là riêng tư => chỉ thành viên mới có quyền gửi
        if (room.isPrivate()) {
            if (!roomMemberService.isRoomMember(roomId, senderId)) {
                log.warn("User {} tried to send message to private room {} but is not a member", senderId, roomId);
                throw new IllegalArgumentException("User is not a member of this private room");
            }
        } else {
            // Phòng công khai: nếu chưa là thành viên thì tự động thêm vào (allow join)
            if (!roomMemberService.isRoomMember(roomId, senderId)) {
                log.info("Auto-adding user {} to public room {}", senderId, roomId);
                RoomMember member = RoomMember.builder()
                        .room(room)
                        .user(sender)
                        .role(RoomMember.Role.MEMBER)
                        .build();
                roomMemberService.saveMember(member);
            }
        }

        Message message = Message.builder()
                .room(room)
                .sender(sender)
                .content(content)
                .fileName(fileName)
                .messageType(messageType)
                .recipientId(recipientId) // 📨 Set recipient for private messages
                .build();

        message = messageRepository.save(message);
        log.info("Message sent successfully: id={}, room={}, sender={}", message.getId(), roomId, senderId);

        // Publish event for WebSocket broadcasting
        eventPublisher.publishEvent(new MessageSentEvent(message));

        // Tạo read status cho tất cả thành viên trong phòng (trừ người gửi)
        List<RoomMember> roomMembers = roomMemberService.getRoomMembers(roomId);
        List<User> members = roomMembers.stream().map(RoomMember::getUser).toList();
        messageReadStatusService.createReadStatusForRoomMembers(message, members);

        return message;
    }

    /**
     * Lấy tin nhắn từ phòng (chỉ thành viên mới có thể xem)
     */
    public List<Message> getMessagesByRoom(Long roomId, Long userId) {
        log.debug("Fetching messages for room: {} by user: {}", roomId, userId);
        if (roomId == null || roomId <= 0) {
            return List.of();
        }

        // Kiểm tra xem người dùng có quyền truy cập phòng này không
        ChatRoom room = chatRoomService.getRoomById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("Room not found"));

        // Phòng công khai: tất cả có thể xem
        // Phòng riêng tư: chỉ thành viên mới xem được
        if (room.isPrivate() && !roomMemberService.isRoomMember(roomId, userId)) {
            log.warn("User {} tried to access messages in private room {} but is not a member", userId, roomId);
            throw new IllegalArgumentException("Access denied: You are not a member of this private room");
        }

        return messageRepository.findByRoomIdOrderByCreatedAtAsc(roomId);
    }

    /**
     * Lấy tin nhắn từ một phòng cụ thể (không kiểm tra quyền - dùng cho internal)
     */
    public List<Message> getMessagesByRoomInternal(Long roomId) {
        log.debug("Fetching messages for room: {} (internal)", roomId);
        if (roomId == null || roomId <= 0) {
            return List.of();
        }
        return messageRepository.findByRoomIdOrderByCreatedAtAsc(roomId);
    }

    public List<Message> getMessagesAfter(Long roomId, Long lastMessageId) {
        log.debug("Fetching messages after id: {} for room: {}", lastMessageId, roomId);
        if (roomId == null || roomId <= 0 || lastMessageId == null || lastMessageId <= 0) {
            return List.of();
        }
        return messageRepository.findByRoomIdAndIdGreaterThanOrderByCreatedAtAsc(roomId, lastMessageId);
    }

    /**
     * Lấy tin nhắn sau một tin nhắn cụ thể (chỉ thành viên mới có thể xem)
     */
    public List<Message> getMessagesAfter(Long roomId, Long lastMessageId, Long userId) {
        log.debug("Fetching messages after id: {} for room: {} by user: {}", lastMessageId, roomId, userId);
        if (roomId == null || roomId <= 0 || lastMessageId == null || lastMessageId <= 0) {
            return List.of();
        }

        // Kiểm tra quyền truy cập
        ChatRoom room = chatRoomService.getRoomById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("Room not found"));

        if (room.isPrivate() && !roomMemberService.isRoomMember(roomId, userId)) {
            log.warn("User {} tried to access messages in private room {} but is not a member", userId, roomId);
            throw new IllegalArgumentException("Access denied: You are not a member of this private room");
        }

        return messageRepository.findByRoomIdAndIdGreaterThanOrderByCreatedAtAsc(roomId, lastMessageId);
    }

    /**
     * Lấy tin nhắn riêng tư giữa 2 người dùng
     * Query messages based on the virtual private room, just like group room
     * messages
     */
    public List<Message> getPrivateMessages(Long userId1, Long userId2) {
        log.info("🔍 Fetching private messages between user {} and {}", userId1, userId2);

        // 🔒 Verify both users exist
        userService.getUserByIdEntity(userId1)
                .orElseThrow(() -> new IllegalArgumentException("User 1 not found: " + userId1));
        userService.getUserByIdEntity(userId2)
                .orElseThrow(() -> new IllegalArgumentException("User 2 not found: " + userId2));

        // 📨 Find the virtual private room between these 2 users
        java.util.Optional<ChatRoom> roomOpt = chatRoomService.getPrivateRoomBetweenUsers(userId1, userId2);

        if (roomOpt.isEmpty()) {
            log.debug("⚠️ No private room found between {} and {} - no messages yet", userId1, userId2);
            return List.of();
        }

        // Get messages from the virtual room (same as group room)
        Long roomId = roomOpt.get().getId();
        List<Message> messages = messageRepository.findByRoomIdOrderByCreatedAtAsc(roomId);
        log.info(" Retrieved {} private messages from room {} between {} and {}",
                messages.size(), roomId, userId1, userId2);

        return messages;
    }

    /**
     * Get or create private room ID between two users
     * Used for private file uploads
     */
    @Transactional
    public Long getOrCreatePrivateRoomId(Long userId1, Long userId2) {
        log.info("🔍 Getting or creating private room between user {} and {}", userId1, userId2);

        // Check for existing room
        java.util.Optional<ChatRoom> existingRoom = chatRoomService.getPrivateRoomBetweenUsers(userId1, userId2);

        if (existingRoom.isPresent()) {
            log.info("✅ Found existing private room: {}", existingRoom.get().getId());
            return existingRoom.get().getId();
        }

        // Create new private room
        User user1 = userService.getUserByIdEntity(userId1)
                .orElseThrow(() -> new IllegalArgumentException("User 1 not found: " + userId1));
        User user2 = userService.getUserByIdEntity(userId2)
                .orElseThrow(() -> new IllegalArgumentException("User 2 not found: " + userId2));

        String virtualRoomName = String.format("PRIVATE_%d_%d",
                Math.min(userId1, userId2), Math.max(userId1, userId2));

        ChatRoom virtualRoom = chatRoomService.createRoom(
                virtualRoomName,
                String.format("Private chat between %s and %s", user1.getUsername(), user2.getUsername()),
                userId1,
                true);

        // Add second user as member
        RoomMember member2 = RoomMember.builder()
                .room(virtualRoom)
                .user(user2)
                .role(RoomMember.Role.MEMBER)
                .build();
        roomMemberService.saveMember(member2);

        log.info("✅ Created new private room: {}", virtualRoom.getId());
        return virtualRoom.getId();
    }

    public Optional<Message> getMessageById(Long id) {
        log.debug("Fetching message by id: {}", id);
        if (id == null || id <= 0) {
            return Optional.empty();
        }
        return messageRepository.findById(id);
    }

    public Message saveMessage(Message message) {
        log.debug("Saving message: id={}", message != null ? message.getId() : "null");
        return messageRepository.save(message);
    }

    public void deleteMessageById(Long id) {
        log.debug("Deleting message: {}", id);
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Invalid message id: " + id);
        }
        messageRepository.deleteById(id);
        log.info("Message deleted successfully: id={}", id);
    }

    // Implement Message interface methods
    @Override
    @Transactional
    public void sendMessage(Long roomId, Long senderId, String content) {
        log.info("Interface: Sending text message to room: {}, sender: {}", roomId, senderId);
        sendMessage(roomId, senderId, content, Message.MessageType.TEXT);
    }

    @Override
    @Transactional
    public void deleteMessage(Long messageId) {
        log.info("Interface: Deleting message: {}", messageId);
        deleteMessageById(messageId);
    }
}
