// package com.example.demo.controller;

// import com.example.demo.entity.Message;
// import com.example.demo.service.MessageService;
// import com.example.demo.service.ChatRoomService;
// import com.example.demo.service.UserService;
// import lombok.RequiredArgsConstructor;
// import lombok.extern.slf4j.Slf4j;
// import org.springframework.http.ResponseEntity;
// import org.springframework.web.bind.annotation.*;

// import java.util.HashMap;
// import java.util.Map;

// @Slf4j
// @RestController
// @RequiredArgsConstructor
// @RequestMapping("/api/debug")
// public class DebugController {

// private final MessageService messageService;
// private final ChatRoomService chatRoomService;
// private final UserService userService;

// @PostMapping("/send-test-message")
// public ResponseEntity<Map<String, Object>> sendTestMessage(
// @RequestParam Long roomId,
// @RequestParam Long senderId,
// @RequestParam String content) {

// Map<String, Object> response = new HashMap<>();

// try {
// log.info("🔵 Testing message save: roomId={}, senderId={}, content={}",
// roomId, senderId, content);

// // Check if room exists
// var room = chatRoomService.getRoomById(roomId);
// if (room.isEmpty()) {
// response.put("error", "Room not found: " + roomId);
// log.error("❌ Room not found: {}", roomId);
// return ResponseEntity.badRequest().body(response);
// }

// // Check if user exists
// var user = userService.getUserByIdEntity(senderId);
// if (user.isEmpty()) {
// response.put("error", "User not found: " + senderId);
// log.error("❌ User not found: {}", senderId);
// return ResponseEntity.badRequest().body(response);
// }

// // Try to save message
// Message message = messageService.sendMessage(roomId, senderId, content,
// Message.MessageType.TEXT);

// response.put("success", true);
// response.put("messageId", message.getId());
// response.put("message", "Message saved successfully");
// log.info(" Message saved: id={}", message.getId());

// return ResponseEntity.ok(response);

// } catch (Exception e) {
// log.error("❌ Error saving message:", e);
// response.put("error", e.getMessage());
// response.put("stackTrace", e.getStackTrace());
// return ResponseEntity.internalServerError().body(response);
// }
// }

// @GetMapping("/message-count")
// public ResponseEntity<Map<String, Object>> getMessageCount() {
// Map<String, Object> response = new HashMap<>();
// try {
// long count = messageService.getMessagesByRoom(1L).size(); // Just count any
// room
// response.put("messageCount", count);
// return ResponseEntity.ok(response);
// } catch (Exception e) {
// response.put("error", e.getMessage());
// return ResponseEntity.internalServerError().body(response);
// }
// }
// }
