package com.clouddrive.dto.upload;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record InitiateUploadRequest(
        @NotBlank @Size(max = 255) String fileName,
        @NotBlank @Size(max = 255) String contentType,
        @Positive long totalSize,
        UUID folderId,
        @NotBlank @Pattern(regexp = "^[a-fA-F0-9]{64}$") String checksumSha256
) {
}
