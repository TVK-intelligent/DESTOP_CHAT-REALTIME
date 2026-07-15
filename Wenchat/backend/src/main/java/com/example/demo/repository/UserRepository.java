package com.example.demo.repository;

import com.example.demo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    /**
     * Tìm kiếm người dùng theo displayName hoặc username (case-insensitive)
     */
    List<User> findByDisplayNameIgnoreCaseContainingOrUsernameIgnoreCaseContaining(String displayName,
            String username);

    /**
     * Tìm tất cả users có status = ONLINE
     */
    List<User> findByStatus(User.Status status);
}
