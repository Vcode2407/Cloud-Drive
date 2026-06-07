package com.clouddrive.event.model;

import java.time.Instant;
import java.util.UUID;

public record SearchIndexEvent(
        UUID fileId,
        SearchIndexOperation operation,
        Instant occurredAt
) {
}
