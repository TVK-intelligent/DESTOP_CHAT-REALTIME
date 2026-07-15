package com.example.demo.repository;

import com.example.demo.entity.RoomInvite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RoomInviteRepository extends JpaRepository<RoomInvite, Long> {
    List<RoomInvite> findByInviteeIdAndStatus(Long inviteeId, RoomInvite.Status status);

    Optional<RoomInvite> findByRoomIdAndInviteeId(Long roomId, Long inviteeId);

    List<RoomInvite> findByRoomId(Long roomId);

    List<RoomInvite> findByRoomIdAndStatus(Long roomId, RoomInvite.Status status);
}
