package com.clouddrive.dto.folder;

import java.time.Instant;
import java.util.UUID;

public record FolderResponse(
        UUID id,
        String name,
        UUID ownerId,
        UUID parentFolderId,
        boolean deleted,
        Instant createdAt,
        Instant updatedAt
) {
}
