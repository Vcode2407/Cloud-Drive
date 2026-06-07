package com.clouddrive.dto.share;

import com.clouddrive.domain.enums.PermissionType;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record ShareRequest(
        @NotNull UUID fileId,
        UUID sharedWithUserId,
        @NotNull PermissionType permission,
        boolean publicLink,
        Instant expiryDate
) {
}
