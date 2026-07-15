package com.example.demo.controller;

import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.Message;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API Controller for Chat Messages
 * Provides endpoints for retrieving chat messages
 */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatRestController {

    private final MessageRepository messageRepository;
    private final ChatRoomRepository chatRoomRepository;

    /**
     * Get recent chat messages
     * GET /api/chat/messages?limit=50&roomId=1
     */
    @GetMapping("/messages")
    public ResponseEntity<Map<String, Object>> getMessages(
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) Long roomId) {

        log.info("Fetching chat messages - limit: {}, roomId: {}", limit, roomId);

        try {
            List<Message> messages;
            if (roomId != null) {
                messages = messageRepository.findByRoomIdOrderByCreatedAtAsc(roomId);
            } else {
                messages = messageRepository.findAll();
            }

            // Keep only last N messages
            if (messages.size() > limit) {
                messages = messages.subList(messages.size() - limit, messages.size());
            }

            Map<String, Object> response = new HashMap<>();
            response.put("messages", messages.stream().map(msg -> {
                Map<String, Object> msgMap = new HashMap<>();
                msgMap.put("id", msg.getId());
                msgMap.put("roomId", msg.getRoom() != null ? msg.getRoom().getId() : null);
                msgMap.put("sender", msg.getSender() != null ? msg.getSender().getUsername() : "Unknown");
                msgMap.put("content", msg.getContent());
                msgMap.put("messageType", msg.getMessageType().toString());
                msgMap.put("createdAt", msg.getCreatedAt());
                msgMap.put("recalled", msg.isRecalled());
                return msgMap;
            }).toList());
            response.put("count", messages.size());
            response.put("timestamp", System.currentTimeMillis());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error fetching messages", e);
            Map<String, Object> error = new HashMap<>();
            error.put("error", e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * Get messages from a specific room
     * GET /api/chat/room/{roomId}/messages?limit=50
     */
    @GetMapping("/room/{roomId}/messages")
    public ResponseEntity<Map<String, Object>> getRoomMessages(
            @PathVariable Long roomId,
            @RequestParam(defaultValue = "50") int limit) {

        log.info("Fetching messages for room: {}, limit: {}", roomId, limit);

        try {
            List<Message> messages = messageRepository.findByRoomIdOrderByCreatedAtAsc(roomId);

            // Keep only last N messages
            if (messages.size() > limit) {
                messages = messages.subList(messages.size() - limit, messages.size());
            }

            Map<String, Object> response = new HashMap<>();
            response.put("roomId", roomId);
            response.put("messages", messages.stream().map(msg -> {
                Map<String, Object> msgMap = new HashMap<>();
                msgMap.put("id", msg.getId());
                msgMap.put("sender", msg.getSender() != null ? msg.getSender().getUsername() : "Unknown");
                msgMap.put("content", msg.getContent());
                msgMap.put("messageType", msg.getMessageType().toString());
                msgMap.put("createdAt", msg.getCreatedAt());
                msgMap.put("recalled", msg.isRecalled());
                return msgMap;
            }).toList());
            response.put("count", messages.size());
            response.put("timestamp", System.currentTimeMillis());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error fetching messages for room {}", roomId, e);
            Map<String, Object> error = new HashMap<>();
            error.put("error", e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * Get all available chat rooms
     * GET /api/chat/rooms
     */
    @GetMapping("/rooms")
    public ResponseEntity<Map<String, Object>> getAllRooms() {
        log.info("Fetching all chat rooms");

        try {
            List<ChatRoom> rooms = chatRoomRepository.findAll();

            Map<String, Object> response = new HashMap<>();
            response.put("rooms", rooms.stream().map(room -> {
                Map<String, Object> roomMap = new HashMap<>();
                roomMap.put("id", room.getId());
                roomMap.put("name", room.getName());
                roomMap.put("description", room.getDescription());
                return roomMap;
            }).toList());
            response.put("count", rooms.size());
            response.put("timestamp", System.currentTimeMillis());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error fetching rooms", e);
            Map<String, Object> error = new HashMap<>();
            error.put("error", e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }
}
