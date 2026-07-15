package com.example.demo.entity;

import jakarta.persistence.*;

import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "message")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private ChatRoom room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @Column(name = "recipient_id", nullable = true)
    private Long recipientId; // 📨 For private messages

    @Lob
    @Column(columnDefinition = "TEXT", nullable = true)
    private String content;

    @Column(name = "file_name", length = 255, nullable = true)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", length = 10)
    @Builder.Default
    private MessageType messageType = MessageType.TEXT;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(nullable = false)
    @Builder.Default
    private boolean deleted = false;

    @Column(nullable = false)
    @Builder.Default
    private boolean recalled = false;

    @Column(name = "recalled_by_user_id", nullable = true)
    private Long recalledByUserId; // User ID of who recalled this message

    @Column(name = "recalled_by_username", nullable = true)
    private String recalledByUsername; // Username of who recalled this message

    @Column(name = "recalled_by_display_name", nullable = true)
    private String recalledByDisplayName; // Display name of who recalled this message

    @OneToMany(mappedBy = "message", cascade = CascadeType.ALL, orphanRemoval = true)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @Builder.Default
    private List<MessageReadStatus> readStatuses = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null)
            this.createdAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public enum MessageType {
        TEXT, IMAGE, FILE, STICKER, VOICE
    }

    public LocalDateTime getTimestamp() {
        return this.createdAt;
    }
}
