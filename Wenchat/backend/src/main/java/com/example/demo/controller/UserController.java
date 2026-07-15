package com.example.demo.controller;

import com.example.demo.dto.UserDto;
import com.example.demo.entity.User;
import com.example.demo.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final SimpMessagingTemplate messagingTemplate;
    private static final String UPLOAD_DIR = "uploads/avatars";

    public UserController(UserService userService, SimpMessagingTemplate messagingTemplate) {
        this.userService = userService;
        this.messagingTemplate = messagingTemplate;
    }

    @GetMapping
    public ResponseEntity<List<UserDto>> getAllUsers() {
        List<UserDto> users = userService.getAllUsers().stream()
                .map(userService::convertToDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(users);
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserDto> getUserById(@PathVariable Long id) {
        UserDto user = userService.getUserById(id);
        return ResponseEntity.ok(user);
    }

    @GetMapping("/username/{username}")
    public ResponseEntity<UserDto> getUserByUsername(@PathVariable String username) {
        UserDto user = userService.getUserByUsername(username);
        return ResponseEntity.ok(user);
    }

    @GetMapping("/me")
    public ResponseEntity<UserDto> getCurrentUser(Authentication authentication) {
        String username = authentication.getName();
        UserDto user = userService.getUserByUsername(username);
        return ResponseEntity.ok(user);
    }

    /**
     * Get all online users
     */
    @GetMapping("/online")
    public ResponseEntity<List<UserDto>> getOnlineUsers() {
        // getAllUsers() already returns UserDto list, just filter by status
        List<UserDto> onlineUsers = userService.getAllUsers().stream()
                .filter(u -> u.getStatus() == User.Status.ONLINE)
                .collect(Collectors.toList());
        return ResponseEntity.ok(onlineUsers);
    }

    /**
     * Search users by keyword
     */
    @GetMapping("/search")
    public ResponseEntity<List<UserDto>> searchUsers(@RequestParam String keyword) {
        List<UserDto> searchResults = userService.searchUsersByKeyword(keyword).stream()
                .map(userService::convertToDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(searchResults);
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserDto> updateUser(
            @PathVariable Long id,
            @RequestParam(required = false) String displayName,
            @RequestParam(required = false) MultipartFile avatar,
            @RequestParam(required = false) Boolean showOnlineStatus,
            Authentication authentication) {

        log.debug("🔧 Update user request - ID: {}, Auth: {}", id,
                authentication != null ? authentication.getName() : "null");

        if (authentication == null) {
            log.warn("⚠️ No authentication found");
            return ResponseEntity.status(401).build();
        }

        // Verify user is updating their own profile
        String currentUsername = authentication.getName();
        log.debug("👤 Current user: {}", currentUsername);

        User currentUser = userService.getUserByUsernameEntity(currentUsername)
                .orElseThrow(() -> {
                    log.error("❌ Current user not found: {}", currentUsername);
                    return new RuntimeException("Current user not found");
                });

        log.debug(" Current user ID: {}, Request ID: {}", currentUser.getId(), id);

        if (!currentUser.getId().equals(id)) {
            log.warn("🚫 Forbidden: User {} trying to update user {}", currentUser.getId(), id);
            return ResponseEntity.status(403).build();
        }

        User user = userService.getUserByIdEntity(id)
                .orElseThrow(() -> {
                    log.error("❌ User not found: {}", id);
                    return new RuntimeException("User not found");
                });

        // Update displayName if provided
        if (displayName != null && !displayName.isEmpty()) {
            log.debug("📝 Updating displayName: {}", displayName);
            user.setDisplayName(displayName);
        }

        // Update showOnlineStatus if provided
        if (showOnlineStatus != null) {
            log.debug("🔒 Updating showOnlineStatus: {}", showOnlineStatus);
            user.setShowOnlineStatus(showOnlineStatus);
        }

        // Handle avatar upload
        if (avatar != null && !avatar.isEmpty()) {
            try {
                log.debug("📷 Processing avatar upload: {}", avatar.getOriginalFilename());
                String avatarUrl = saveAvatar(avatar);
                user.setAvatarUrl(avatarUrl);
                log.info(" Avatar saved: {}", avatarUrl);
            } catch (IOException e) {
                log.error("❌ Failed to upload avatar", e);
                throw new RuntimeException("Failed to upload avatar: " + e.getMessage());
            }
        }

        User updatedUser = userService.saveUserEntity(user);
        log.info(" User updated successfully: {}", id);

        // Broadcast status update if showOnlineStatus was changed
        // This notifies other users to refresh their online lists
        if (showOnlineStatus != null) {
            Map<String, Object> statusUpdate = Map.of(
                    "userId", updatedUser.getId(),
                    "username", updatedUser.getUsername(),
                    "displayName",
                    updatedUser.getDisplayName() != null ? updatedUser.getDisplayName() : updatedUser.getUsername(),
                    "status", updatedUser.getStatus().name(),
                    "isOnline", updatedUser.getStatus() == User.Status.ONLINE,
                    "showOnlineStatus",
                    updatedUser.getShowOnlineStatus() != null ? updatedUser.getShowOnlineStatus() : true);
            messagingTemplate.convertAndSend("/topic/user-status", statusUpdate);
            log.info("📡 Broadcast showOnlineStatus change for user {}", id);
        }

        return ResponseEntity.ok(userService.convertToDto(updatedUser));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.ok("User deleted successfully");
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<UserDto> updateUserStatus(@PathVariable Long id, @RequestParam User.Status status) {
        User user = userService.getUserByIdEntity(id)
                .orElseThrow(() -> new RuntimeException("User not found"));
        user.setStatus(status);
        User updatedUser = userService.saveUserEntity(user);
        return ResponseEntity.ok(userService.convertToDto(updatedUser));
    }

    /**
     * Endpoint để set user thành OFFLINE
     * Được gọi từ beforeunload event via sendBeacon
     */
    @PostMapping("/set-offline")
    public ResponseEntity<?> setUserOffline(@RequestBody Map<String, Object> request) {
        try {
            Long userId = ((Number) request.get("userId")).longValue();
            log.info("🔴 Setting user {} to OFFLINE via REST endpoint", userId);

            User user = userService.getUserByIdEntity(userId)
                    .orElseThrow(() -> new RuntimeException("User not found"));

            user.setStatus(User.Status.OFFLINE);
            user.setLastHeartbeat(LocalDateTime.now());
            userService.saveUserEntity(user);

            log.info(" User {} set to OFFLINE", userId);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error(" Error setting user offline: {}", e.getMessage());
            return ResponseEntity.status(500).build();
        }
    }

    @PostMapping("/{id}/avatar")
    public ResponseEntity<UserDto> uploadAvatar(
            @PathVariable Long id,
            @RequestParam("avatar") MultipartFile avatar,
            Authentication authentication) {

        log.debug(" Avatar upload request - ID: {}, File: {}", id, avatar.getOriginalFilename());

        if (authentication == null) {
            log.warn(" No authentication found");
            return ResponseEntity.status(401).build();
        }

        // Verify user is updating their own profile
        String currentUsername = authentication.getName();
        User currentUser = userService.getUserByUsernameEntity(currentUsername)
                .orElseThrow(() -> new RuntimeException("Current user not found"));

        if (!currentUser.getId().equals(id)) {
            log.warn(" Forbidden: User {} trying to upload for user {}", currentUser.getId(), id);
            return ResponseEntity.status(403).build();
        }

        if (avatar == null || avatar.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        try {
            User user = userService.getUserByIdEntity(id)
                    .orElseThrow(() -> new RuntimeException("User not found"));

            String avatarUrl = saveAvatar(avatar);
            user.setAvatarUrl(avatarUrl);

            User updatedUser = userService.saveUserEntity(user);
            log.info(" Avatar uploaded successfully for user: {}", id);
            return ResponseEntity.ok(userService.convertToDto(updatedUser));
        } catch (IOException e) {
            log.error(" Failed to upload avatar", e);
            return ResponseEntity.status(500).build();
        }
    }

    private String saveAvatar(MultipartFile file) throws IOException {
        // Create upload directory in the external uploads folder (matches
        // application.properties)
        Path uploadPath = Paths.get("E:", "Wenchat", "uploads", "image");

        log.debug(" Upload directory: {}", uploadPath.toAbsolutePath());
        Files.createDirectories(uploadPath);
        log.debug(" Directory created/exists");

        // Generate unique filename - normalize all avatars to PNG format
        String filename = UUID.randomUUID().toString() + ".png";

        // Save file
        Path filePath = uploadPath.resolve(filename);
        log.debug(" Saving avatar file to: {}", filePath.toAbsolutePath());
        Files.write(filePath, file.getBytes());
        log.info(" Avatar file saved successfully: {} ({} bytes)", filePath.toAbsolutePath(), file.getSize());

        // Return relative URL with .png extension
        String avatarUrl = "/uploads/image/" + filename;
        log.debug(" Returning avatar URL: {}", avatarUrl);
        return avatarUrl;
    }
}
