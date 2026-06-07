package com.clouddrive.event.model;

import java.time.Instant;
import java.util.UUID;

public record UploadCompletedEvent(
        UUID fileId,
        UUID ownerId,
        String s3Key,
        String fileName,
        String contentType,
        long fileSize,
        String hash,
        int version,
        String uploadMode,
        Instant occurredAt
) {
}
