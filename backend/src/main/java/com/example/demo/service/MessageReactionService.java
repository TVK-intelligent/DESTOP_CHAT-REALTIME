package com.example.demo.service;

import com.example.demo.entity.Message;
import com.example.demo.entity.MessageReaction;
import com.example.demo.entity.User;
import com.example.demo.repository.MessageReactionRepository;
import com.example.demo.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 😀 MessageReaction Service - Handles emoji reactions on messages
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageReactionService {

    private final MessageReactionRepository reactionRepository;
    private final MessageRepository messageRepository;
    private final UserService userService;

    /**
     * Add or toggle a reaction
     * If the same reaction exists, remove it (toggle behavior)
     * 
     * @return the reaction if added, null if removed (toggled off)
     */
    @Transactional
    public MessageReaction toggleReaction(Long messageId, Long userId, String emoji) {
        log.info("😀 Toggling reaction {} from user {} on message {}", emoji, userId, messageId);

        // Check if reaction already exists
        Optional<MessageReaction> existing = reactionRepository
                .findByMessageIdAndUserIdAndEmoji(messageId, userId, emoji);

        if (existing.isPresent()) {
            // Remove existing reaction (toggle off)
            reactionRepository.delete(existing.get());
            log.info("❌ Removed reaction {} from user {} on message {}", emoji, userId, messageId);
            return null;
        }

        // Add new reaction
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new RuntimeException("Message not found: " + messageId));

        User user = userService.getUserByIdEntity(userId)
                .orElseThrow(() -> new RuntimeException("User not found: " + userId));

        MessageReaction reaction = MessageReaction.builder()
                .message(message)
                .user(user)
                .emoji(emoji)
                .build();

        reaction = reactionRepository.save(reaction);
        log.info("✅ Added reaction {} from user {} on message {}", emoji, userId, messageId);
        return reaction;
    }

    /**
     * Remove a specific reaction
     */
    @Transactional
    public boolean removeReaction(Long messageId, Long userId, String emoji) {
        Optional<MessageReaction> reaction = reactionRepository
                .findByMessageIdAndUserIdAndEmoji(messageId, userId, emoji);

        if (reaction.isPresent()) {
            reactionRepository.delete(reaction.get());
            log.info("❌ Removed reaction {} from user {} on message {}", emoji, userId, messageId);
            return true;
        }
        return false;
    }

    /**
     * Get all reactions for a message
     */
    public List<Map<String, Object>> getReactions(Long messageId) {
        List<MessageReaction> reactions = reactionRepository.findByMessageId(messageId);
        return reactions.stream()
                .map(r -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("id", r.getId());
                    map.put("messageId", r.getMessage().getId());
                    map.put("userId", r.getUser().getId());
                    map.put("username", r.getUser().getUsername());
                    map.put("displayName", r.getUser().getDisplayName());
                    map.put("emoji", r.getEmoji());
                    map.put("createdAt", r.getCreatedAt());
                    return map;
                })
                .collect(Collectors.toList());
    }

    /**
     * Get reaction summary (emoji -> count) for a message
     */
    public Map<String, Object> getReactionSummary(Long messageId) {
        List<MessageReaction> reactions = reactionRepository.findByMessageId(messageId);

        // Group by emoji and count
        Map<String, Long> emojiCounts = reactions.stream()
                .collect(Collectors.groupingBy(MessageReaction::getEmoji, Collectors.counting()));

        // Group by emoji and collect user info
        Map<String, List<Map<String, Object>>> emojiUsers = new HashMap<>();
        for (MessageReaction r : reactions) {
            emojiUsers.computeIfAbsent(r.getEmoji(), k -> new ArrayList<>())
                    .add(Map.of(
                            "userId", r.getUser().getId(),
                            "username", r.getUser().getUsername(),
                            "displayName", r.getUser().getDisplayName() != null ? r.getUser().getDisplayName()
                                    : r.getUser().getUsername()));
        }

        Map<String, Object> summary = new HashMap<>();
        summary.put("messageId", messageId);
        summary.put("counts", emojiCounts);
        summary.put("users", emojiUsers);
        summary.put("total", reactions.size());

        return summary;
    }

    /**
     * Check if user has reacted with specific emoji
     */
    public boolean hasUserReacted(Long messageId, Long userId, String emoji) {
        return reactionRepository.existsByMessageIdAndUserIdAndEmoji(messageId, userId, emoji);
    }
}
