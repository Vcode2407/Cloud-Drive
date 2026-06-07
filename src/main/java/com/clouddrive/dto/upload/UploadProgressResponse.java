package com.clouddrive.dto.upload;

import com.clouddrive.domain.enums.UploadStatus;
import java.util.UUID;

public record UploadProgressResponse(
        UUID uploadSessionId,
        long uploadedBytes,
        long totalSize,
        double progress,
        UploadStatus status
) {
}
