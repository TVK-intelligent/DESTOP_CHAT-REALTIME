package com.example.demo.repository;

import com.example.demo.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findByRoomIdOrderByCreatedAtAsc(Long roomId);

    List<Message> findByRoomIdAndIdGreaterThanOrderByCreatedAtAsc(Long roomId, Long lastMessageId);

    @Query("SELECT m FROM Message m LEFT JOIN FETCH m.room LEFT JOIN FETCH m.sender WHERE m.id = ?1")
    Optional<Message> findByIdWithRoomAndSender(Long id);
}
