package com.clouddrive.dto.upload;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record PresignedUploadRequest(
        @NotBlank
        @Size(max = 255)
        String fileName,

        @NotBlank
        @Size(max = 255)
        String contentType,

        @Positive
        long totalSize,

        @NotBlank
        @Pattern(regexp = "^[a-fA-F0-9]{64}$", message = "must be a SHA-256 hex digest")
        String checksumSha256,

        UUID folderId,

        @Min(60)
        @Max(3600)
        Integer expiresInSeconds
) {
}
