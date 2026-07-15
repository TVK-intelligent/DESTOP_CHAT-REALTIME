package com.example.demo.repository;

import com.example.demo.entity.ChatRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {
    List<ChatRoom> findByOwnerId(Long ownerId);

    List<ChatRoom> findByIsPrivateFalse();

    // Find room with owner eagerly loaded
    @Query("SELECT r FROM ChatRoom r LEFT JOIN FETCH r.owner WHERE r.id = :id")
    Optional<ChatRoom> findByIdWithOwner(@Param("id") Long id);

    // Find room with owner and members eagerly loaded
    @Query("SELECT r FROM ChatRoom r LEFT JOIN FETCH r.owner LEFT JOIN FETCH r.members WHERE r.id = :id")
    Optional<ChatRoom> findByIdWithOwnerAndMembers(@Param("id") Long id);

    // Find all rooms with owners eagerly loaded
    @Query("SELECT r FROM ChatRoom r LEFT JOIN FETCH r.owner")
    List<ChatRoom> findAllWithOwner();

    // Find public rooms with owners eagerly loaded
    @Query("SELECT r FROM ChatRoom r LEFT JOIN FETCH r.owner WHERE r.isPrivate = false")
    List<ChatRoom> findByIsPrivateFalseWithOwner();

    // Find all private rooms
    @Query("SELECT r FROM ChatRoom r WHERE r.isPrivate = true")
    List<ChatRoom> findByIsPrivateTrue();

    // Find rooms by owner with owner eagerly loaded
    @Query("SELECT r FROM ChatRoom r LEFT JOIN FETCH r.owner WHERE r.owner.id = :ownerId")
    List<ChatRoom> findByOwnerIdWithOwner(@Param("ownerId") Long ownerId);

    // Get owner ID directly from database
    @Query("SELECT r.owner.id FROM ChatRoom r WHERE r.id = :id")
    Optional<Long> findOwnerIdById(@Param("id") Long id);
    
    // Find private room by name (for virtual 1-1 rooms with pattern PRIVATE_userId1_userId2)
    @Query("SELECT r FROM ChatRoom r WHERE r.isPrivate = true AND r.name = :name")
    Optional<ChatRoom> findByNameAndPrivate(@Param("name") String name);
}
