package com.example.demo.controller;

import com.example.demo.dto.RoomInviteDto;
import com.example.demo.entity.RoomInvite;
import com.example.demo.service.RoomInviteService;
import com.example.demo.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/room-invites")
public class RoomInviteController {

    private final RoomInviteService roomInviteService;
    private final UserService userService;

    public RoomInviteController(RoomInviteService roomInviteService, UserService userService) {
        this.roomInviteService = roomInviteService;
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<RoomInviteDto> inviteUserToRoom(@RequestParam Long roomId, @RequestParam Long inviteeId,
            Authentication auth) {
        Long inviterId = userService.getUserByUsernameEntity(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"))
                .getId();
        RoomInvite invite = roomInviteService.inviteUserToRoom(roomId, inviterId, inviteeId);
        return ResponseEntity.ok(convertToDto(invite));
    }

    @PostMapping("/{inviteId}/accept")
    public ResponseEntity<?> acceptInvite(@PathVariable Long inviteId, Authentication auth) {
        Long userId = userService.getUserByUsernameEntity(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"))
                .getId();
        roomInviteService.acceptInvite(inviteId, userId);
        return ResponseEntity.ok("Invite accepted successfully");
    }

    @PostMapping("/{inviteId}/decline")
    public ResponseEntity<?> declineInvite(@PathVariable Long inviteId, Authentication auth) {
        Long userId = userService.getUserByUsernameEntity(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"))
                .getId();
        roomInviteService.declineRoomInvite(inviteId, userId);
        return ResponseEntity.ok("Invite declined successfully");
    }

    @GetMapping("/pending")
    public ResponseEntity<List<RoomInviteDto>> getPendingInvites(Authentication auth) {
        Long userId = userService.getUserByUsernameEntity(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"))
                .getId();
        List<RoomInviteDto> invites = roomInviteService.getPendingInvites(userId).stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());

        // Debug logging
        System.out.println(" DEBUG: Pending invites count: " + invites.size());
        invites.forEach(invite -> {
            System.out.println("  - Invite from: " + invite.getInviter().getDisplayName() +
                    ", Avatar URL: " + invite.getInviter().getAvatarUrl());
        });

        return ResponseEntity.ok(invites);
    }

    @GetMapping("/{id}")
    public ResponseEntity<RoomInviteDto> getInviteById(@PathVariable Long id) {
        RoomInvite invite = roomInviteService.getInviteById(id)
                .orElseThrow(() -> new RuntimeException("Invite not found"));
        return ResponseEntity.ok(convertToDto(invite));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteInvite(@PathVariable Long id) {
        roomInviteService.deleteInvite(id);
        return ResponseEntity.ok("Invite deleted successfully");
    }

    @GetMapping("/room/{roomId}/available-friends")
    public ResponseEntity<List<Object>> getAvailableFriendsForRoom(@PathVariable Long roomId,
            Authentication auth) {
        Long userId = userService.getUserByUsernameEntity(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"))
                .getId();
        List<Object> availableFriends = roomInviteService.getAvailableFriendsForRoom(roomId, userId);

        // Debug logging
        System.out.println("👥 DEBUG: Available friends count: " + availableFriends.size());
        availableFriends.forEach(friend -> {
            System.out.println("  - Friend: " + friend +
                    ", Type: " + friend.getClass().getSimpleName());
        });

        return ResponseEntity.ok(availableFriends);
    }

    @GetMapping("/room/{roomId}/invited-users")
    public ResponseEntity<List<Object>> getInvitedUsersForRoom(@PathVariable Long roomId) {
        List<Object> invitedUsers = roomInviteService.getInvitedUsersForRoom(roomId);

        // Debug logging
        System.out.println("⏳ DEBUG: Invited users count: " + invitedUsers.size());
        invitedUsers.forEach(user -> {
            System.out.println("  - User: " + user +
                    ", Type: " + user.getClass().getSimpleName());
        });

        return ResponseEntity.ok(invitedUsers);
    }

    private RoomInviteDto convertToDto(RoomInvite invite) {
        RoomInviteDto dto = new RoomInviteDto();
        dto.setId(invite.getId());
        dto.setRoomId(invite.getRoom().getId());
        dto.setRoomName(invite.getRoom().getName());
        dto.setInviter(userService.convertToDto(invite.getInviter()));
        dto.setInvitee(userService.convertToDto(invite.getInvitee()));
        dto.setType(invite.getType());
        dto.setStatus(invite.getStatus());
        dto.setCreatedAt(invite.getCreatedAt());
        return dto;
    }
}
