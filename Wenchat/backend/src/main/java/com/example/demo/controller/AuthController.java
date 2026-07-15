package com.example.demo.controller;

import com.example.demo.dto.AuthRequest;
import com.example.demo.dto.AuthResponse;
import com.example.demo.dto.RegisterRequest;
import com.example.demo.entity.User;
import com.example.demo.repository.UserRepository;
import com.example.demo.util.JwtUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/auth")
public class AuthController {

        private final AuthenticationManager authenticationManager;
        private final UserRepository userRepository;
        private final PasswordEncoder passwordEncoder;
        private final JwtUtil jwtUtil;
        private final SimpMessagingTemplate messagingTemplate;

        public AuthController(AuthenticationManager authenticationManager, UserRepository userRepository,
                        PasswordEncoder passwordEncoder, JwtUtil jwtUtil, SimpMessagingTemplate messagingTemplate) {
                this.authenticationManager = authenticationManager;
                this.userRepository = userRepository;
                this.passwordEncoder = passwordEncoder;
                this.jwtUtil = jwtUtil;
                this.messagingTemplate = messagingTemplate;
        }

        @PostMapping("/register")
        public ResponseEntity<?> register(@RequestBody RegisterRequest request) {
                if (userRepository.existsByUsername(request.getUsername())) {
                        return ResponseEntity.badRequest().body("Username already exists");
                }

                User user = User.builder()
                                .username(request.getUsername())
                                .password(passwordEncoder.encode(request.getPassword()))
                                .displayName(request.getDisplayName())
                                .status(User.Status.OFFLINE)
                                .build();

                userRepository.save(user);
                return ResponseEntity.ok("User registered successfully");
        }

        @PostMapping("/login")
        public ResponseEntity<?> login(@RequestBody AuthRequest request) {
                Authentication authentication = authenticationManager.authenticate(
                                new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));

                SecurityContextHolder.getContext().setAuthentication(authentication);
                String jwt = jwtUtil
                                .generateToken((org.springframework.security.core.userdetails.User) authentication
                                                .getPrincipal());

                // Get user data
                User user = userRepository.findByUsername(request.getUsername())
                                .orElseThrow(() -> new RuntimeException("User not found"));

                // Set user status to ONLINE (don't change showOnlineStatus preference)
                user.setStatus(User.Status.ONLINE);
                user.setLastHeartbeat(java.time.LocalDateTime.now());
                userRepository.save(user);

                // 🟢 Broadcast ONLINE status to all connected clients for real-time update
                try {
                        String statusJson = String.format(
                                        "{\"userId\":%d,\"username\":\"%s\",\"displayName\":\"%s\",\"status\":\"ONLINE\",\"isOnline\":true,\"timestamp\":\"%s\"}",
                                        user.getId(),
                                        user.getUsername(),
                                        user.getDisplayName() != null ? user.getDisplayName() : user.getUsername(),
                                        LocalDateTime.now());
                        messagingTemplate.convertAndSend("/topic/user-status", statusJson);
                        log.info("📢 Broadcasted login status for user: {}", user.getUsername());
                } catch (Exception e) {
                        log.error("Error broadcasting login status: {}", e.getMessage());
                }

                // Build response with user data
                return ResponseEntity.ok(AuthResponse.builder()
                                .token(jwt)
                                .id(user.getId())
                                .username(user.getUsername())
                                .displayName(user.getDisplayName())
                                .avatarUrl(user.getAvatarUrl())
                                .status(user.getStatus())
                                .createdAt(user.getCreatedAt())
                                .build());
        }

        @PostMapping("/logout")
        public ResponseEntity<?> logout(Authentication authentication) {
                if (authentication != null) {
                        String username = authentication.getName();
                        User user = userRepository.findByUsername(username)
                                        .orElse(null);

                        if (user != null) {
                                // Set user status to OFFLINE (don't change showOnlineStatus preference)
                                user.setStatus(User.Status.OFFLINE);
                                userRepository.save(user);

                                // 🔴 FIX: Broadcast status change to all connected clients in real-time
                                try {
                                        String statusJson = String.format(
                                                        "{\"userId\":%d,\"username\":\"%s\",\"displayName\":\"%s\",\"status\":\"OFFLINE\",\"isOnline\":false,\"timestamp\":\"%s\"}",
                                                        user.getId(),
                                                        user.getUsername(),
                                                        user.getDisplayName() != null ? user.getDisplayName() : "",
                                                        LocalDateTime.now());
                                        messagingTemplate.convertAndSend("/topic/user-status", statusJson);
                                        log.info("📢 Broadcasted logout status for user: {}", username);
                                } catch (Exception e) {
                                        log.error("Error broadcasting logout status: {}", e.getMessage());
                                }
                        }
                }

                return ResponseEntity.ok(java.util.Map.of("message", "Logged out successfully"));
        }
}
