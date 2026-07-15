package com.example.demo.service;

import com.example.demo.entity.Message;
import com.example.demo.entity.MessageReadStatus;
import com.example.demo.entity.User;
import com.example.demo.repository.MessageReadStatusRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class MessageReadStatusService {

    private final MessageReadStatusRepository messageReadStatusRepository;

    /**
     * Tạo read status record cho tất cả users trong phòng (khi có tin nhắn mới)
     */
    public void createReadStatusForRoomMembers(Message message, List<User> roomMembers) {
        for (User member : roomMembers) {
            // Không tạo read status cho người gửi
            if (!member.getId().equals(message.getSender().getId())) {
                MessageReadStatus readStatus = MessageReadStatus.builder()
                        .message(message)
                        .user(member)
                        .isRead(false)
                        .build();
                messageReadStatusRepository.save(readStatus);
                log.debug("Created read status for message {} and user {}", message.getId(), member.getId());
            }
        }
    }

    /**
     * Đánh dấu một tin nhắn là đã đọc bởi user
     */
    public void markMessageAsRead(Long messageId, Long userId) {
        Optional<MessageReadStatus> readStatus = messageReadStatusRepository.findByMessageIdAndUserId(messageId,
                userId);

        if (readStatus.isPresent()) {
            MessageReadStatus status = readStatus.get();
            if (!status.isRead()) {
                status.setRead(true);
                status.setReadAt(LocalDateTime.now());
                messageReadStatusRepository.save(status);
                log.info("Message {} marked as read by user {}", messageId, userId);
            }
        }
    }

    /**
     * Đánh dấu tất cả tin nhắn trong phòng là đã đọc bởi user
     */
    public void markAllMessagesInRoomAsRead(Long roomId, Long userId) {
        List<MessageReadStatus> unreadMessages = messageReadStatusRepository
                .findUnreadMessagesByRoomAndUser(roomId, userId);

        for (MessageReadStatus status : unreadMessages) {
            status.setRead(true);
            status.setReadAt(LocalDateTime.now());
            messageReadStatusRepository.save(status);
        }
        log.info("Marked {} messages as read in room {} for user {}",
                unreadMessages.size(), roomId, userId);
    }

    /**
     * Lấy số lượng tin nhắn chưa đọc trong một phòng
     */
    public int getUnreadMessageCount(Long roomId, Long userId) {
        return messageReadStatusRepository.countUnreadMessagesByRoomAndUser(roomId, userId);
    }

    /**
     * Lấy số lượng tin nhắn chưa đọc tổng cộng của user
     */
    public int getTotalUnreadMessageCount(Long userId) {
        return messageReadStatusRepository.countAllUnreadMessagesByUser(userId);
    }

    /**
     * Lấy danh sách tin nhắn chưa đọc trong một phòng
     */
    public List<MessageReadStatus> getUnreadMessagesInRoom(Long roomId, Long userId) {
        return messageReadStatusRepository.findUnreadMessagesByRoomAndUser(roomId, userId);
    }

    /**
     * Lấy danh sách tất cả tin nhắn chưa đọc của user
     */
    public List<MessageReadStatus> getAllUnreadMessages(Long userId) {
        return messageReadStatusRepository.findAllUnreadMessagesByUser(userId);
    }

    /**
     * Kiểm tra xem user đã đọc tin nhắn chưa
     */
    public boolean isMessageRead(Long messageId, Long userId) {
        Optional<MessageReadStatus> readStatus = messageReadStatusRepository.findByMessageIdAndUserId(messageId,
                userId);
        return readStatus.isPresent() && readStatus.get().isRead();
    }

    /**
     * Xóa read status khi xóa tin nhắn
     */
    public void deleteReadStatusForMessage(Long messageId) {
        messageReadStatusRepository.deleteByMessageId(messageId);
        log.debug("Deleted read statuses for message {}", messageId);
    }

    /**
     * Lấy số lượng tin nhắn chưa đọc trong cuộc trò chuyện riêng tư
     */
    public int getUnreadPrivateMessageCount(Long userId, Long senderId) {
        return messageReadStatusRepository.countUnreadPrivateMessages(userId, senderId);
    }

    /**
     * Đánh dấu tất cả tin nhắn riêng tư từ một người gửi là đã đọc
     */
    public void markAllPrivateMessagesAsRead(Long userId, Long senderId) {
        List<MessageReadStatus> unreadMessages = messageReadStatusRepository
                .findUnreadPrivateMessages(userId, senderId);

        for (MessageReadStatus status : unreadMessages) {
            status.setRead(true);
            status.setReadAt(LocalDateTime.now());
            messageReadStatusRepository.save(status);
        }
        log.info("📨 Marked {} private messages from user {} as read for user {}",
                unreadMessages.size(), senderId, userId);
    }
}
