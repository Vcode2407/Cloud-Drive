package com.clouddrive.dto.user;

import com.clouddrive.domain.enums.Role;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        Role role,
        Instant createdAt
) {
}
