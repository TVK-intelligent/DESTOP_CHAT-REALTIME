package com.example.demo.service.ipml;

import com.example.demo.dto.ChatRoomDto;
import java.util.List;

public interface ChatRoomIpml {
    public void createChatRoom(ChatRoomDto chatRoomDto);

    public ChatRoomDto getChatRoom(Long id);

    public List<ChatRoomDto> getAllChatRooms();

    public ChatRoomDto getChatRoomByName(String name);

    public void updateChatRoom(Long id, ChatRoomDto chatRoomDto);

    public void deleteChatRoom(Long id);

    public List<ChatRoomDto> getPublicChatRooms();

    public List<ChatRoomDto> getChatRoomsByOwner(Long ownerId);
}
