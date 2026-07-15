package com.example.demo.dto;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.JsonGetter;

import java.time.LocalDateTime;
import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
public class ChatRoomDto {
    private Long id;
    private String name;
    private String description;
    private String avatarUrl;
    private boolean isPrivate;
    private Integer maxMembers;
    private UserDto owner;
    private LocalDateTime createdAt;
    private List<UserDto> members;
    private Long memberCount;

    // Getters
    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public boolean isPrivate() {
        return isPrivate;
    }

    public UserDto getOwner() {
        return owner;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public List<UserDto> getMembers() {
        return members;
    }

    public Long getMemberCount() {
        return memberCount;
    }

    public Integer getMaxMembers() {
        return maxMembers;
    }

    // Setters
    public void setId(Long id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    @JsonSetter("isPrivate")
    public void setIsPrivate(boolean isPrivate) {
        this.isPrivate = isPrivate;
    }

    public void setOwner(UserDto owner) {
        this.owner = owner;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public void setMembers(List<UserDto> members) {
        this.members = members;
    }

    public void setMemberCount(Long memberCount) {
        this.memberCount = memberCount;
    }

    public void setMaxMembers(Integer maxMembers) {
        this.maxMembers = maxMembers;
    }

    @JsonGetter("isPrivate")
    public boolean getIsPrivate() {
        return isPrivate;
    }
}
