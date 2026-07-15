package com.example.demo.repository;

import com.example.demo.entity.MessageReaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 😀 MessageReaction Repository
 */
@Repository
public interface MessageReactionRepository extends JpaRepository<MessageReaction, Long> {

    /**
     * Find all reactions for a message
     */
    List<MessageReaction> findByMessageId(Long messageId);

    /**
     * Find reactions by user for a message
     */
    List<MessageReaction> findByMessageIdAndUserId(Long messageId, Long userId);

    /**
     * Find specific reaction (user + emoji + message)
     */
    Optional<MessageReaction> findByMessageIdAndUserIdAndEmoji(Long messageId, Long userId, String emoji);

    /**
     * Check if a specific reaction exists
     */
    boolean existsByMessageIdAndUserIdAndEmoji(Long messageId, Long userId, String emoji);

    /**
     * Count reactions by emoji for a message
     */
    long countByMessageIdAndEmoji(Long messageId, String emoji);

    /**
     * Delete a specific reaction
     */
    void deleteByMessageIdAndUserIdAndEmoji(Long messageId, Long userId, String emoji);

    /**
     * Get reaction summary (emoji counts) for a message
     */
    @Query("SELECT r.emoji, COUNT(r) FROM MessageReaction r WHERE r.message.id = :messageId GROUP BY r.emoji")
    List<Object[]> getReactionSummary(Long messageId);
}
