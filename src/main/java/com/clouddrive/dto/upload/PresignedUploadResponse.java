package com.clouddrive.dto.upload;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record PresignedUploadResponse(
        UUID uploadSessionId,
        String s3Key,
        URI uploadUrl,
        String method,
        Map<String, String> requiredHeaders,
        Instant expiresAt
) {
}
