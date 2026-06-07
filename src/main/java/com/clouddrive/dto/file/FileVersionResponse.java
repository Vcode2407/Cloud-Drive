package com.clouddrive.dto.file;

import java.time.Instant;
import java.util.UUID;

public record FileVersionResponse(
        UUID id,
        UUID fileId,
        int versionNumber,
        long fileSize,
        String hash,
        String contentType,
        Instant createdAt
) {
}
