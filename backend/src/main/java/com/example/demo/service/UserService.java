package com.example.demo.service;

import com.example.demo.dto.UserDto;
import com.example.demo.entity.User;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.ipml.UserIpml;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService implements UserIpml {

    private final UserRepository userRepository;

    public List<User> getAllUsersEntity() {
        log.debug("Fetching all users");
        return userRepository.findAll();
    }

    public Optional<User> getUserByIdEntity(Long id) {
        log.debug("Fetching user by id: {}", id);
        if (id == null || id <= 0) {
            log.warn("Invalid user id: {}", id);
            return Optional.empty();
        }
        return userRepository.findById(id);
    }

    public Optional<User> getUserByUsernameEntity(String username) {
        log.debug("Fetching user by username: {}", username);
        if (username == null || username.isBlank()) {
            log.warn("Invalid username: {}", username);
            return Optional.empty();
        }
        return userRepository.findByUsername(username);
    }

    public User saveUserEntity(User user) {
        log.debug("Saving user: {}", user != null ? user.getUsername() : "null");
        return userRepository.save(user);
    }

    public UserDto updateUserEntity(Long id, UserDto userDto) {
        log.debug("Updating user: {}", id);
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Invalid user id: " + id);
        }
        if (userDto == null) {
            throw new IllegalArgumentException("UserDto cannot be null");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + id));

        if (userDto.getDisplayName() != null && !userDto.getDisplayName().isBlank()) {
            user.setDisplayName(userDto.getDisplayName());
        }
        if (userDto.getAvatarUrl() != null && !userDto.getAvatarUrl().isBlank()) {
            user.setAvatarUrl(userDto.getAvatarUrl());
        }
        if (userDto.getStatus() != null) {
            user.setStatus(userDto.getStatus());
        }

        log.info("User {} updated successfully", id);
        return convertToDto(userRepository.save(user));
    }

    public void deleteUser(Long id) {
        log.debug("Deleting user: {}", id);
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Invalid user id: " + id);
        }
        userRepository.deleteById(id);
        log.info("User {} deleted successfully", id);
    }

    public boolean existsByUsername(String username) {
        log.debug("Checking if username exists: {}", username);
        if (username == null || username.isBlank()) {
            return false;
        }
        return userRepository.existsByUsername(username);
    }

    /**
     * Tìm kiếm người dùng theo displayName hoặc username
     */
    public List<User> searchUsers(String query) {
        log.debug("Searching users with query: {}", query);
        if (query == null || query.isBlank()) {
            return List.of();
        }
        return userRepository.findByDisplayNameIgnoreCaseContainingOrUsernameIgnoreCaseContaining(query, query);
    }

    public List<User> searchUsersByKeyword(String keyword) {
        return searchUsers(keyword);
    }

    public UserDto convertToDto(User user) {
        if (user == null) {
            return null;
        }
        // Return showOnlineStatus directly so client can decide how to display
        Boolean showOnlineStatus = user.getShowOnlineStatus() != null ? user.getShowOnlineStatus() : true;

        return new UserDto(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getAvatarUrl(),
                user.getStatus(),
                showOnlineStatus,
                user.getCreatedAt());
    }

    // Implement UserIpml interface methods
    @Override
    public List<UserDto> getAllUsers() {
        log.info("Getting all users as DTOs");
        return getAllUsersEntity().stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    @Override
    public UserDto getUserById(Long id) {
        log.info("Getting user by id: {}", id);
        return getUserByIdEntity(id)
                .map(this::convertToDto)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + id));
    }

    @Override
    public UserDto getUserByUsername(String username) {
        log.info("Getting user by username: {}", username);
        return getUserByUsernameEntity(username)
                .map(this::convertToDto)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + username));
    }

    @Override
    public UserDto saveUser(UserDto userDto) {
        log.info("Saving new user: {}", userDto != null ? userDto.getUsername() : "null");
        if (userDto == null) {
            throw new IllegalArgumentException("UserDto cannot be null");
        }
        User user = new User();
        user.setUsername(userDto.getUsername());
        user.setDisplayName(userDto.getDisplayName());
        user.setAvatarUrl(userDto.getAvatarUrl());
        user.setStatus(userDto.getStatus());
        return convertToDto(saveUserEntity(user));
    }

    @Override
    public UserDto updateUser(Long id, UserDto userDto) {
        log.info("Updating user: {}", id);
        return updateUserEntity(id, userDto);
    }

    @Override
    public UserDto convertToDto(Object user) {
        if (user instanceof User) {
            return convertToDto((User) user);
        }
        return null;
    }
}
