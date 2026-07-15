package com.example.demo.dto;

import com.example.demo.entity.Friendship;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FriendshipDto {
    private Long id;
    private UserDto user;
    private UserDto friend;
    private Friendship.Status status;
    private LocalDateTime createdAt;
}
