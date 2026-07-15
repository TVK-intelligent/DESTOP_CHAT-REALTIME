package com.example.demo.event;

import com.example.demo.entity.Message;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class MessageSentEvent {
    private final Message message;
}