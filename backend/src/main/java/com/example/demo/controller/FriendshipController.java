package com.example.demo.controller;

import com.example.demo.dto.FriendshipDto;
import com.example.demo.dto.UserDto;
import com.example.demo.entity.Friendship;
import com.example.demo.service.FriendshipService;
import com.example.demo.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/friends")
@RequiredArgsConstructor
@Slf4j
public class FriendshipController {

    private final FriendshipService friendshipService;
    private final UserService userService;

    /**
     * Gửi lời mời kết bạn
     */
    @PostMapping("/request")
    public ResponseEntity<?> sendFriendRequest(@RequestParam Long friendId, Authentication auth) {
        try {
            Long userId = userService.getUserByUsernameEntity(auth.getName())
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            log.info("User {} sending friend request to user {}", userId, friendId);
            Friendship friendship = friendshipService.sendFriendRequestEntity(userId, friendId);
            return ResponseEntity.ok(convertToDto(friendship));
        } catch (IllegalStateException e) {
            log.warn("Friend request validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            log.warn("Friend request validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            log.error("Error sending friend request", e);
            return ResponseEntity.internalServerError().body(Map.of("message", "Error sending friend request"));
        }
    }

    /**
     * Chấp nhận lời mời kết bạn
     */
    @PostMapping("/{friendshipId}/accept")
    public ResponseEntity<FriendshipDto> acceptFriendRequest(@PathVariable Long friendshipId, Authentication auth) {
        Long userId = userService.getUserByUsernameEntity(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"))
                .getId();
        Friendship friendship = friendshipService.acceptFriendRequestEntity(friendshipId, userId);
        return ResponseEntity.ok(convertToDto(friendship));
    }

    /**
     * Lấy danh sách bạn bè của người dùng (chỉ những lời mời đã chấp nhận)
     */
    @GetMapping
    public ResponseEntity<List<FriendshipDto>> getFriends(Authentication auth) {
        Long userId = userService.getUserByUsernameEntity(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"))
                .getId();
        List<FriendshipDto> friends = friendshipService.getFriendsEntity(userId).stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(friends);
    }

    /**
     * Lấy danh sách lời mời kết bạn đang chờ xử lý
     */
    @GetMapping("/pending")
    public ResponseEntity<List<FriendshipDto>> getPendingRequests(Authentication auth) {
        Long userId = userService.getUserByUsernameEntity(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"))
                .getId();
        List<FriendshipDto> pending = friendshipService.getPendingRequests(userId).stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(pending);
    }

    /**
     * Từ chối lời mời kết bạn
     */
    @DeleteMapping("/{friendshipId}/decline")
    public ResponseEntity<?> declineFriendRequest(@PathVariable Long friendshipId, Authentication auth) {
        try {
            Long userId = userService.getUserByUsernameEntity(auth.getName())
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            friendshipService.deleteFriendship(friendshipId);
            log.info("Friend request {} declined by user {}", friendshipId, userId);
            return ResponseEntity.ok("Friend request declined successfully");
        } catch (Exception e) {
            log.error("Error declining friend request", e);
            return ResponseEntity.internalServerError().body("Error declining friend request");
        }
    }

    /**
     * Xóa bạn bè
     */
    /**
     * Xóa bạn bè
     */
    @DeleteMapping("/{friendshipId}")
    public ResponseEntity<?> removeFriend(@PathVariable Long friendshipId, Authentication auth) {
        try {
            Long userId = userService.getUserByUsernameEntity(auth.getName())
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            friendshipService.deleteFriendship(friendshipId);
            log.info("User {} removed friend {}", userId, friendshipId);
            return ResponseEntity.ok("Friend removed successfully");
        } catch (Exception e) {
            log.error("Error removing friend", e);
            return ResponseEntity.internalServerError().body("Error removing friend");
        }
    }

    /**
     * Tìm kiếm người dùng theo tên hoặc username
     */
    @GetMapping("/search")
    public ResponseEntity<List<UserDto>> searchUsers(@RequestParam String query, Authentication auth) {
        try {
            Long userId = userService.getUserByUsernameEntity(auth.getName())
                    .orElseThrow(() -> new RuntimeException("User not found"))
                    .getId();

            List<UserDto> results = userService.searchUsers(query).stream()
                    .filter(user -> !user.getId().equals(userId)) // Loại bỏ chính mình
                    .map(userService::convertToDto)
                    .collect(Collectors.toList());

            log.info("User {} searched for: {}", userId, query);
            return ResponseEntity.ok(results);
        } catch (Exception e) {
            log.error("Error searching users", e);
            return ResponseEntity.internalServerError().body(List.of());
        }
    }

    private FriendshipDto convertToDto(Friendship friendship) {
        FriendshipDto dto = new FriendshipDto();
        dto.setId(friendship.getId());
        dto.setUser(userService.convertToDto(friendship.getUser()));
        dto.setFriend(userService.convertToDto(friendship.getFriend()));
        dto.setStatus(friendship.getStatus());
        dto.setCreatedAt(friendship.getCreatedAt());
        return dto;
    }
}
