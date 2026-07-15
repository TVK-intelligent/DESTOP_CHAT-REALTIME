package com.example.demo.repository;

import com.example.demo.entity.MessageReadStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MessageReadStatusRepository extends JpaRepository<MessageReadStatus, Long> {

        // Tìm read status của một user cho một tin nhắn
        Optional<MessageReadStatus> findByMessageIdAndUserId(Long messageId, Long userId);

        // Lấy danh sách tất cả các tin nhắn chưa đọc của user trong một phòng
        @Query("SELECT mrs FROM MessageReadStatus mrs " +
                        "WHERE mrs.user.id = :userId " +
                        "AND mrs.message.room.id = :roomId " +
                        "AND mrs.isRead = false")
        List<MessageReadStatus> findUnreadMessagesByRoomAndUser(@Param("roomId") Long roomId,
                        @Param("userId") Long userId);

        // Đếm số tin nhắn chưa đọc của user trong một phòng
        @Query("SELECT COUNT(mrs) FROM MessageReadStatus mrs " +
                        "WHERE mrs.user.id = :userId " +
                        "AND mrs.message.room.id = :roomId " +
                        "AND mrs.isRead = false")
        int countUnreadMessagesByRoomAndUser(@Param("roomId") Long roomId,
                        @Param("userId") Long userId);

        // Lấy tất cả unread messages của user trong tất cả phòng
        @Query("SELECT mrs FROM MessageReadStatus mrs " +
                        "WHERE mrs.user.id = :userId " +
                        "AND mrs.isRead = false")
        List<MessageReadStatus> findAllUnreadMessagesByUser(@Param("userId") Long userId);

        // Đếm tổng số tin nhắn chưa đọc của user
        @Query("SELECT COUNT(mrs) FROM MessageReadStatus mrs " +
                        "WHERE mrs.user.id = :userId " +
                        "AND mrs.isRead = false")
        int countAllUnreadMessagesByUser(@Param("userId") Long userId);

        // Xóa read status khi xóa tin nhắn (cascade)
        void deleteByMessageId(Long messageId);

        // Xóa tất cả read status của user trong một phòng
        void deleteByMessageRoomIdAndUserId(Long roomId, Long userId);

        // Get unread count for private messages between two users
        @Query("SELECT COUNT(mrs) FROM MessageReadStatus mrs " +
                        "WHERE mrs.message.recipientId IS NOT NULL " +
                        "AND mrs.user.id = :userId " +
                        "AND mrs.message.sender.id = :senderId " +
                        "AND mrs.isRead = false")
        int countUnreadPrivateMessages(@Param("userId") Long userId, @Param("senderId") Long senderId);

        // Get unread private messages from a specific sender
        @Query("SELECT mrs FROM MessageReadStatus mrs " +
                        "WHERE mrs.message.recipientId IS NOT NULL " +
                        "AND mrs.user.id = :userId " +
                        "AND mrs.message.sender.id = :senderId " +
                        "AND mrs.isRead = false")
        List<MessageReadStatus> findUnreadPrivateMessages(@Param("userId") Long userId,
                        @Param("senderId") Long senderId);
}
