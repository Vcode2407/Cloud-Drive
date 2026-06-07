package com.clouddrive.event.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEvent(
        UUID actorId,
        String actorEmail,
        String action,
        String targetType,
        String targetId,
        String outcome,
        String sourceIp,
        Map<String, Object> metadata,
        Instant occurredAt
) {
}
