package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * 🚫 BannedMember Entity - Stores banned users for each room
 */
@Entity
@Table(name = "banned_member", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "room_id", "user_id" })
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BannedMember {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private ChatRoom room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "banned_by_id", nullable = false)
    private User bannedBy;

    @Column(length = 255)
    private String reason;

    @Column(name = "banned_at")
    private LocalDateTime bannedAt;

    @PrePersist
    protected void onCreate() {
        if (this.bannedAt == null) {
            this.bannedAt = LocalDateTime.now();
        }
    }
}
