package com.example.demo.repository;

import com.example.demo.entity.BannedMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 🚫 BannedMember Repository
 */
@Repository
public interface BannedMemberRepository extends JpaRepository<BannedMember, Long> {

    /**
     * Find all banned members of a room
     */
    List<BannedMember> findByRoomId(Long roomId);

    /**
     * Find a specific banned member entry
     */
    Optional<BannedMember> findByRoomIdAndUserId(Long roomId, Long userId);

    /**
     * Check if a user is banned from a room
     */
    boolean existsByRoomIdAndUserId(Long roomId, Long userId);

    /**
     * Delete ban entry when unbanning
     */
    void deleteByRoomIdAndUserId(Long roomId, Long userId);
}
