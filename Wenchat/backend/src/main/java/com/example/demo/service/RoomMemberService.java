package com.example.demo.service;

import com.example.demo.entity.RoomMember;
import com.example.demo.repository.RoomMemberRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoomMemberService {

    private final RoomMemberRepository roomMemberRepository;

    /**
     * Kiểm tra xem người dùng có phải là thành viên của phòng không
     */
    public boolean isRoomMember(Long roomId, Long userId) {
        log.debug("Checking if user {} is member of room {}", userId, roomId);
        if (roomId == null || roomId <= 0 || userId == null || userId <= 0) {
            return false;
        }
        Optional<RoomMember> member = roomMemberRepository.findByRoomIdAndUserId(roomId, userId);
        return member.isPresent();
    }

    /**
     * Lấy danh sách tất cả phòng của một người dùng
     */
    public List<RoomMember> getRoomsByUser(Long userId) {
        log.debug("Fetching all rooms for user: {}", userId);
        if (userId == null || userId <= 0) {
            return List.of();
        }
        return roomMemberRepository.findByUserId(userId);
    }

    /**
     * Lấy thông tin thành viên trong phòng
     */
    public Optional<RoomMember> getRoomMember(Long roomId, Long userId) {
        log.debug("Fetching room member: room={}, user={}", roomId, userId);
        if (roomId == null || roomId <= 0 || userId == null || userId <= 0) {
            return Optional.empty();
        }
        return roomMemberRepository.findByRoomIdAndUserId(roomId, userId);
    }

    /**
     * Lấy danh sách tất cả thành viên của phòng
     */
    public List<RoomMember> getRoomMembers(Long roomId) {
        log.debug("Fetching all members of room: {}", roomId);
        if (roomId == null || roomId <= 0) {
            return List.of();
        }
        return roomMemberRepository.findByRoomId(roomId);
    }

    /**
     * Kiểm tra xem người dùng có phải chủ phòng không
     */
    public boolean isRoomOwner(Long roomId, Long userId) {
        log.debug("Checking if user {} is owner of room {}", userId, roomId);
        return getRoomMember(roomId, userId)
                .map(member -> member.getRole() == RoomMember.Role.OWNER)
                .orElse(false);
    }

    /**
     * Lưu thông tin thành viên phòng
     */
    public RoomMember saveMember(RoomMember member) {
        log.debug("Saving room member");
        return roomMemberRepository.save(member);
    }

    /**
     * Xóa thành viên khỏi phòng
     */
    public void removeMember(Long roomId, Long userId) {
        log.debug("Removing user {} from room {}", userId, roomId);
        getRoomMember(roomId, userId).ifPresent(member -> {
            roomMemberRepository.delete(member);
            log.info("User {} removed from room {}", userId, roomId);
        });
    }

    /**
     * Thêm thành viên vào phòng
     */
    public void addMemberToRoom(Long roomId, Long userId) {
        log.debug("Adding user {} to room {}", userId, roomId);

        // Kiểm tra xem người dùng đã là thành viên chưa
        if (isRoomMember(roomId, userId)) {
            log.info("User {} is already a member of room {}", userId, roomId);
            return;
        }

        // TODO: Cần inject ChatRoomService và UserService để lấy entities
        // Tạm thời implement sau khi refactor
    }

    /**
     * Lấy danh sách tất cả thành viên với role của phòng
     */
    public List<RoomMember> getRoomMembersWithRole(Long roomId) {
        log.debug("Fetching all members with roles for room: {}", roomId);
        if (roomId == null || roomId <= 0) {
            return List.of();
        }
        return roomMemberRepository.findByRoomId(roomId);
    }

    /**
     * Đuổi thành viên khỏi phòng (chỉ chủ phòng)
     */
    public boolean kickMember(Long roomId, Long userId, Long requesterId) {
        log.debug("Attempting to kick user {} from room {} by user {}", userId, roomId, requesterId);

        // Kiểm tra quyền - chỉ chủ phòng mới được đuổi
        if (!isRoomOwner(roomId, requesterId)) {
            log.warn("User {} tried to kick from room {} but is not owner", requesterId, roomId);
            return false;
        }

        // Không thể tự đuổi chính mình
        if (userId.equals(requesterId)) {
            log.warn("User {} tried to kick themselves from room {}", userId, roomId);
            return false;
        }

        // Thực hiện xóa
        removeMember(roomId, userId);
        log.info("User {} has been kicked from room {} by user {}", userId, roomId, requesterId);
        return true;
    }

    /**
     * Kiểm tra xem người dùng có phải admin của phòng không
     */
    public boolean isRoomAdmin(Long roomId, Long userId) {
        log.debug("Checking if user {} is admin of room {}", userId, roomId);
        return getRoomMember(roomId, userId)
                .map(member -> member.getRole() == RoomMember.Role.ADMIN)
                .orElse(false);
    }

    /**
     * Kiểm tra xem người dùng có phải owner hoặc admin không
     */
    public boolean isRoomOwnerOrAdmin(Long roomId, Long userId) {
        return getRoomMember(roomId, userId)
                .map(member -> member.getRole() == RoomMember.Role.OWNER || member.getRole() == RoomMember.Role.ADMIN)
                .orElse(false);
    }

    /**
     * Lấy role của thành viên trong phòng
     */
    public RoomMember.Role getMemberRole(Long roomId, Long userId) {
        return getRoomMember(roomId, userId)
                .map(RoomMember::getRole)
                .orElse(null);
    }

    /**
     * Cập nhật role của thành viên
     */
    public boolean updateMemberRole(Long roomId, Long userId, RoomMember.Role newRole) {
        log.info("Updating role of user {} in room {} to {}", userId, roomId, newRole);
        Optional<RoomMember> memberOpt = getRoomMember(roomId, userId);
        if (memberOpt.isPresent()) {
            RoomMember member = memberOpt.get();
            member.setRole(newRole);
            roomMemberRepository.save(member);
            log.info("✅ Role updated successfully");
            return true;
        }
        log.warn("❌ Member not found");
        return false;
    }

    /**
     * Kiểm tra xem requester có thể kick target không
     * - Owner có thể kick bất kỳ ai (trừ chính mình)
     * - Admin có thể kick Member (không kick Admin khác)
     */
    public boolean canKickMember(Long roomId, Long requesterId, Long targetId) {
        if (requesterId.equals(targetId)) {
            return false; // Không thể tự kick
        }

        RoomMember.Role requesterRole = getMemberRole(roomId, requesterId);
        RoomMember.Role targetRole = getMemberRole(roomId, targetId);

        if (requesterRole == null || targetRole == null) {
            return false;
        }

        // Owner có thể kick bất kỳ ai
        if (requesterRole == RoomMember.Role.OWNER) {
            return true;
        }

        // Admin chỉ có thể kick Member
        if (requesterRole == RoomMember.Role.ADMIN && targetRole == RoomMember.Role.MEMBER) {
            return true;
        }

        return false;
    }
}
