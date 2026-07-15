package com.example.demo.dto;

import com.example.demo.entity.User;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserDto {
    private Long id;
    private String username;
    private String displayName;
    private String avatarUrl;
    private User.Status status;

    @JsonProperty("showOnlineStatus")
    private Boolean showOnlineStatus;

    private LocalDateTime createdAt;
}
