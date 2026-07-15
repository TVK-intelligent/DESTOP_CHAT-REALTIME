package com.example.demo.service.ipml;

import com.example.demo.dto.RoomInviteDto;
import java.util.List;

public interface RoomInviteIpml {
    public void sendRoomInvite(Long roomId, Long inviterId, Long inviteeId);

    public void acceptRoomInvite(Long inviteId, Long userId);

    public void declineRoomInvite(Long inviteId, Long userId);

    public List<RoomInviteDto> getRoomInvites(Long userId);

    public List<Long> getInvitedRooms(Long userId);
}
