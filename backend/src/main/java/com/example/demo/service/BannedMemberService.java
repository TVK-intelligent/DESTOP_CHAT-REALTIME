package com.example.demo.service;

import com.example.demo.entity.BannedMember;
import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.User;
import com.example.demo.repository.BannedMemberRepository;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 🚫 BannedMemberService - Manages banned members in chat rooms
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BannedMemberService {

    private final BannedMemberRepository bannedMemberRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final UserRepository userRepository;

    /**
     * Ban a user from a room
     * 
     * @return true if banned successfully, false if already banned or error
     */
    @Transactional
    public boolean banMember(Long roomId, Long userId, Long bannedById, String reason) {
        try {
            // Check if already banned
            if (bannedMemberRepository.existsByRoomIdAndUserId(roomId, userId)) {
                log.warn("🚫 User {} is already banned from room {}", userId, roomId);
                return false;
            }

            // Get entities
            ChatRoom room = chatRoomRepository.findById(roomId).orElse(null);
            User user = userRepository.findById(userId).orElse(null);
            User bannedBy = userRepository.findById(bannedById).orElse(null);

            if (room == null || user == null || bannedBy == null) {
                log.error("🚫 Invalid room, user, or banner ID");
                return false;
            }

            // Create ban entry
            BannedMember ban = BannedMember.builder()
                    .room(room)
                    .user(user)
                    .bannedBy(bannedBy)
                    .reason(reason)
                    .bannedAt(LocalDateTime.now())
                    .build();

            bannedMemberRepository.save(ban);
            log.info("🚫 User {} banned from room {} by {}", userId, roomId, bannedById);
            return true;
        } catch (Exception e) {
            log.error("🚫 Error banning user: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Unban a user from a room
     * 
     * @return true if unbanned successfully
     */
    @Transactional
    public boolean unbanMember(Long roomId, Long userId) {
        try {
            if (!bannedMemberRepository.existsByRoomIdAndUserId(roomId, userId)) {
                log.warn("🚫 User {} is not banned from room {}", userId, roomId);
                return false;
            }

            bannedMemberRepository.deleteByRoomIdAndUserId(roomId, userId);
            log.info("✅ User {} unbanned from room {}", userId, roomId);
            return true;
        } catch (Exception e) {
            log.error("🚫 Error unbanning user: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Check if a user is banned from a room
     */
    public boolean isBanned(Long roomId, Long userId) {
        return bannedMemberRepository.existsByRoomIdAndUserId(roomId, userId);
    }

    /**
     * Get all banned members of a room
     */
    public List<BannedMember> getBannedMembers(Long roomId) {
        return bannedMemberRepository.findByRoomId(roomId);
    }
}
