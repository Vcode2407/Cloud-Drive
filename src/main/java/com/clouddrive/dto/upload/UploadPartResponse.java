package com.clouddrive.dto.upload;

import java.util.UUID;

public record UploadPartResponse(
        UUID uploadSessionId,
        int partNumber,
        String eTag,
        long uploadedBytes,
        double progress
) {
}
