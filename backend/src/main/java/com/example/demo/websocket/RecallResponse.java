package com.example.demo.websocket;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecallResponse {

    @JsonProperty("id")
    private Long id;

    @JsonProperty("messageId")
    private Long messageId;

    @JsonProperty("roomId")
    private Long roomId;

    @JsonProperty("senderId")
    private Long senderId;

    @JsonProperty("senderUsername")
    private String senderUsername;

    @JsonProperty("senderDisplayName")
    private String senderDisplayName;

    @JsonProperty("content")
    private String content;

    @JsonProperty("messageType")
    private String messageType;

    @JsonProperty("timestamp")
    private String timestamp; // Use String instead of LocalDateTime

    @JsonProperty("recalled")
    private boolean recalled;

    @JsonProperty("forRecaller")
    private boolean forRecaller; // Đánh dấu nếu đây là event cho người thu hồi
}
