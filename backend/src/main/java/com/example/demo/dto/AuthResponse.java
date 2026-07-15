package com.example.demo.dto;

import com.example.demo.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthResponse {
    private String token;
    private Long id;
    private String username;
    private String displayName;
    private String avatarUrl;
    private User.Status status;
    private LocalDateTime createdAt;

    // Constructor cho backward compatibility
    public AuthResponse(String token) {
        this.token = token;
    }
}
