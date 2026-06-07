package com.clouddrive.dto.share;

import com.clouddrive.domain.enums.PermissionType;
import java.time.Instant;
import java.util.UUID;

public record ShareResponse(
        UUID id,
        UUID fileId,
        UUID sharedWithUserId,
        PermissionType permission,
        String token,
        boolean publicLink,
        Instant expiryDate,
        Instant createdAt
) {
}
