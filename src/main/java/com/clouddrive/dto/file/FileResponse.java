package com.clouddrive.dto.file;

import com.clouddrive.domain.enums.UploadStatus;
import java.time.Instant;
import java.util.UUID;

public record FileResponse(
        UUID id,
        String name,
        UUID ownerId,
        UUID folderId,
        long fileSize,
        String hash,
        String contentType,
        UploadStatus uploadStatus,
        int version,
        boolean deleted,
        Instant createdAt,
        Instant updatedAt
) {
}
