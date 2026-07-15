package com.example.demo.service;

import com.example.demo.dto.ChatRoomDto;
import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.RoomMember;
import com.example.demo.entity.User;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.RoomMemberRepository;
import com.example.demo.service.ipml.ChatRoomIpml;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatRoomService implements ChatRoomIpml {

    private final ChatRoomRepository chatRoomRepository;
    private final RoomMemberRepository roomMemberRepository;
    @Lazy
    private final UserService userService;
    @Lazy
    private final BannedMemberService bannedMemberService;
    private final RoomMemberService roomMemberService;

    @Transactional
    public ChatRoom createRoom(String name, String description, Long ownerId, boolean isPrivate) {
        log.debug("Creating chat room: name={}, private={}, owner={}", name, isPrivate, ownerId);

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Room name cannot be null or empty");
        }
        if (ownerId == null || ownerId <= 0) {
            throw new IllegalArgumentException("Invalid owner id: " + ownerId);
        }

        User owner = userService.getUserByIdEntity(ownerId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + ownerId));

        ChatRoom room = ChatRoom.builder()
                .name(name)
                .description(description)
                .isPrivate(isPrivate)
                .maxMembers(null) // Không giới hạn mặc định
                .owner(owner)
                .build();

        room = chatRoomRepository.save(room);
        log.info("Chat room created successfully: id={}, name={}", room.getId(), room.getName());

        // Add owner as member
        RoomMember member = RoomMember.builder()
                .room(room)
                .user(owner)
                .role(RoomMember.Role.OWNER)
                .build();
        roomMemberRepository.save(member);

        return room;
    }

    public List<ChatRoom> getAllRooms() {
        log.debug("Fetching all chat rooms");
        return chatRoomRepository.findAllWithOwner();
    }

    public List<ChatRoom> getPublicRooms() {
        log.debug("Fetching public chat rooms");
        return chatRoomRepository.findByIsPrivateFalseWithOwner();
    }

    /**
     * 🚫 Get public rooms excluding rooms where user is banned
     */
    public List<ChatRoom> getPublicRoomsForUser(Long userId) {
        log.debug("Fetching public chat rooms for user: {}", userId);
        List<ChatRoom> publicRooms = chatRoomRepository.findByIsPrivateFalseWithOwner();

        // Filter out rooms where user is banned
        return publicRooms.stream()
                .filter(room -> !bannedMemberService.isBanned(room.getId(), userId))
                .collect(java.util.stream.Collectors.toList());
    }

    /**
     * Lấy danh sách tất cả phòng mà người dùng là thành viên
     * (chỉ những phòng mà người dùng có quyền truy cập)
     */
    public List<ChatRoom> getUserRooms(Long userId) {
        log.debug("Fetching user rooms for user: {}", userId);
        if (userId == null || userId <= 0) {
            return List.of();
        }
        return roomMemberService.getRoomsByUser(userId).stream()
                .map(RoomMember::getRoom)
                .collect(Collectors.toList());
    }

    /**
     * Lấy danh sách phòng công khai + phòng riêng tư mà người dùng là thành viên
     * (phòng công khai có thể truy cập của tất cả, phòng riêng tư chỉ thành viên)
     */
    public List<ChatRoom> getAccessibleRooms(Long userId) {
        log.debug("Fetching accessible rooms for user: {}", userId);
        if (userId == null || userId <= 0) {
            return List.of();
        }

        List<ChatRoom> publicRooms = getPublicRooms();
        List<ChatRoom> userRooms = getUserRooms(userId);

        // Hợp nhất: phòng công khai + phòng riêng tư mà người dùng là thành viên
        List<ChatRoom> result = publicRooms.stream()
                .collect(Collectors.toList());
        result.addAll(userRooms.stream()
                .filter(room -> room.isPrivate())
                .collect(Collectors.toList()));

        return result;
    }

    public List<ChatRoom> getRoomsByOwner(Long ownerId) {
        log.debug("Fetching chat rooms for owner: {}", ownerId);
        if (ownerId == null || ownerId <= 0) {
            return List.of();
        }
        return chatRoomRepository.findByOwnerIdWithOwner(ownerId);
    }

    /**
     * Tìm private 1-1 room giữa 2 người dùng
     */
    public Optional<ChatRoom> getPrivateRoomBetweenUsers(Long userId1, Long userId2) {
        log.debug("Looking for private room between user {} and {}", userId1, userId2);

        // 🔍 Generate the room name pattern and query directly by name
        String virtualRoomName = String.format("PRIVATE_%d_%d",
                Math.min(userId1, userId2), Math.max(userId1, userId2));
        log.debug("Looking for private room with name: {}", virtualRoomName);

        var roomOpt = chatRoomRepository.findByNameAndPrivate(virtualRoomName);

        if (roomOpt.isPresent()) {
            log.info(" Found private room by name: {} (ID: {})", virtualRoomName, roomOpt.get().getId());
            return roomOpt;
        }

        log.debug("⚠️ Private room not found by name: {}", virtualRoomName);

        // Fallback: Search by members (in case the name format changed)
        var rooms = chatRoomRepository.findByIsPrivateTrue();
        log.debug("Fallback: Found {} private rooms total", rooms.size());

        return rooms.stream()
                .filter(room -> {
                    List<Long> memberIds = roomMemberRepository.findByRoomId(room.getId())
                            .stream()
                            .map(member -> member.getUser().getId())
                            .collect(Collectors.toList());

                    boolean matches = memberIds.size() == 2
                            && memberIds.contains(userId1)
                            && memberIds.contains(userId2);

                    if (matches) {
                        log.debug(" Found matching private room {} with members {}", room.getId(), memberIds);
                    }

                    return matches;
                })
                .findFirst();
    }

    /**
     * Tạo private 1-1 room mới cho 2 người dùng
     */
    @Transactional
    public ChatRoom createPrivateRoom(String name, Long ownerId) {
        log.info("Creating private 1-1 room: name={}, owner={}", name, ownerId);
        return createRoom(name, "Private 1-1 conversation", ownerId, true);
    }

    public Optional<ChatRoom> getRoomById(Long id) {
        log.debug("Fetching chat room by id: {}", id);
        if (id == null || id <= 0) {
            return Optional.empty();
        }
        return chatRoomRepository.findByIdWithOwner(id);
    }

    // Method to get room with members loaded (for member listing)
    public Optional<ChatRoom> getRoomByIdWithMembers(Long id) {
        log.debug("Fetching chat room with members by id: {}", id);
        if (id == null || id <= 0) {
            return Optional.empty();
        }
        return chatRoomRepository.findByIdWithOwnerAndMembers(id);
    }

    public ChatRoom saveRoom(ChatRoom room) {
        log.debug("Saving chat room: {}", room != null ? room.getName() : "null");
        return chatRoomRepository.save(room);
    }

    public void deleteRoom(Long id) {
        log.debug("Deleting chat room: {}", id);
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Invalid room id: " + id);
        }

        try {
            ChatRoom room = chatRoomRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Room not found: " + id));

            log.info("🗑️ Deleting all related data for room: {}", id);
            // The cascade delete in the entity should handle this,
            // but if there are issues, we delete related data first

            chatRoomRepository.deleteById(id);
            log.info(" Chat room deleted successfully: id={}", id);
        } catch (Exception e) {
            log.error("❌ Error deleting room {}: {}", id, e.getMessage(), e);
            throw e;
        }
    }

    // Implement interface methods
    @Override
    @Transactional
    public void createChatRoom(ChatRoomDto chatRoomDto) {
        log.info("Interface: Creating chat room from DTO");
        if (chatRoomDto == null || chatRoomDto.getOwner() == null) {
            throw new IllegalArgumentException("ChatRoomDto or Owner cannot be null");
        }

        User owner = userService.getUserByIdEntity(chatRoomDto.getOwner().getId())
                .orElseThrow(() -> new IllegalArgumentException("Owner not found: " + chatRoomDto.getOwner().getId()));

        ChatRoom room = ChatRoom.builder()
                .name(chatRoomDto.getName())
                .description(chatRoomDto.getDescription())
                .isPrivate(chatRoomDto.isPrivate())
                .owner(owner)
                .build();

        room = chatRoomRepository.save(room);
        log.info("Chat room created from DTO: id={}, name={}", room.getId(), room.getName());

        // Add owner as member
        RoomMember member = RoomMember.builder()
                .room(room)
                .user(owner)
                .role(RoomMember.Role.OWNER)
                .build();
        roomMemberRepository.save(member);
    }

    @Override
    public ChatRoomDto getChatRoom(Long id) {
        log.info("Interface: Getting chat room: {}", id);
        return getRoomById(id).map(this::convertToDto)
                .orElseThrow(() -> new IllegalArgumentException("Chat room not found: " + id));
    }

    @Override
    public List<ChatRoomDto> getAllChatRooms() {
        log.info("Interface: Getting all chat rooms");
        return getAllRooms().stream().map(this::convertToDto).toList();
    }

    @Override
    public ChatRoomDto getChatRoomByName(String name) {
        log.info("Interface: Getting chat room by name: {}", name);
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Room name cannot be null or empty");
        }
        return getAllRooms().stream()
                .filter(room -> room.getName().equals(name))
                .findFirst()
                .map(this::convertToDto)
                .orElseThrow(() -> new IllegalArgumentException("Chat room not found: " + name));
    }

    @Override
    @Transactional
    public void updateChatRoom(Long id, ChatRoomDto chatRoomDto) {
        log.info("Interface: Updating chat room: {}", id);
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Invalid room id: " + id);
        }
        if (chatRoomDto == null) {
            throw new IllegalArgumentException("ChatRoomDto cannot be null");
        }

        ChatRoom room = getRoomById(id)
                .orElseThrow(() -> new IllegalArgumentException("Chat room not found: " + id));

        if (chatRoomDto.getName() != null && !chatRoomDto.getName().isBlank()) {
            room.setName(chatRoomDto.getName());
        }
        if (chatRoomDto.getDescription() != null && !chatRoomDto.getDescription().isBlank()) {
            room.setDescription(chatRoomDto.getDescription());
        }

        chatRoomRepository.save(room);
        log.info("Chat room updated successfully: id={}", id);
    }

    @Override
    @Transactional
    public void deleteChatRoom(Long id) {
        log.info("Interface: Deleting chat room: {}", id);
        deleteRoom(id);
    }

    @Transactional(readOnly = true)
    private ChatRoomDto convertToDto(ChatRoom room) {
        if (room == null) {
            return null;
        }
        ChatRoomDto dto = new ChatRoomDto();
        dto.setId(room.getId());
        dto.setName(room.getName());
        dto.setDescription(room.getDescription());
        dto.setIsPrivate(room.isPrivate());
        dto.setMaxMembers(room.getMaxMembers());
        dto.setOwner(userService.convertToDto(room.getOwner()));
        dto.setCreatedAt(room.getCreatedAt());
        return dto;
    }

    @Override
    public List<ChatRoomDto> getPublicChatRooms() {
        log.info("Interface: Getting public chat rooms");
        return getPublicRooms().stream().map(this::convertToDto).toList();
    }

    @Override
    public List<ChatRoomDto> getChatRoomsByOwner(Long ownerId) {
        log.info("Interface: Getting chat rooms by owner: {}", ownerId);
        return getRoomsByOwner(ownerId).stream().map(this::convertToDto).toList();
    }
}
