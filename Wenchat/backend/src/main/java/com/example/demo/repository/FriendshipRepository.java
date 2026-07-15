package com.example.demo.repository;

import com.example.demo.entity.Friendship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FriendshipRepository extends JpaRepository<Friendship, Long> {
    List<Friendship> findByUserIdOrFriendId(Long userId, Long friendId);

    Optional<Friendship> findByUserIdAndFriendId(Long userId, Long friendId);

    Optional<Friendship> findByUserIdAndFriendIdAndStatus(Long userId, Long friendId, Friendship.Status status);

    List<Friendship> findByUserIdAndStatus(Long userId, Friendship.Status status);

    List<Friendship> findByFriendIdAndStatus(Long friendId, Friendship.Status status);

}
