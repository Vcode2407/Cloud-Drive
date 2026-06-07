package com.clouddrive.dto.upload;

import java.util.UUID;

public record InitiateUploadResponse(
        UUID uploadSessionId,
        String s3Key,
        long totalSize
) {
}
