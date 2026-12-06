package com.datasync.auth.mapper;

import com.datasync.auth.dto.UserResponse;
import com.datasync.user.entity.User;

public final class UserMapper {
    private UserMapper() {}

    public static UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getCreatedAt());
    }
}
