package com.example.demo.dto;

import com.example.demo.entity.RoomInvite;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoomInviteDto {
    private Long id;
    private Long roomId;
    private String roomName;
    private UserDto inviter;
    private UserDto invitee;
    private RoomInvite.Type type;
    private RoomInvite.Status status;
    private LocalDateTime createdAt;
}
