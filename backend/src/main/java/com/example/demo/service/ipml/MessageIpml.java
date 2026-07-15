package com.example.demo.service.ipml;

public interface MessageIpml {
    public void sendMessage(Long roomId, Long senderId, String content);
    public void deleteMessage(Long messageId);

    
} 
