package com.example.demo.service.ipml;

import com.example.demo.dto.FriendshipDto;
import java.util.List;

public interface FriendShipIpml {
    public void sendFriendRequest(Long userId, Long friendId);

    public void acceptFriendRequest(Long userId, Long friendId);

    public void declineFriendRequest(Long userId, Long friendId);

    public List<Long> getFriends(Long userId);

    public List<Long> getFriendRequests(Long userId);

    public List<FriendshipDto> getFriendshipDtos(Long userId);
}
