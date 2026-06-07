package com.clouddrive.audit;

import com.clouddrive.domain.entity.FileMetadata;
import com.clouddrive.domain.entity.Share;
import com.clouddrive.domain.entity.User;
import com.clouddrive.event.CloudDriveEventPublisher;
import com.clouddrive.event.model.AuditEvent;
import com.clouddrive.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final CloudDriveEventPublisher eventPublisher;
    private final ClientIpResolver clientIpResolver;

    public void registrationSucceeded(User user) {
        record(user, "REGISTER", "USER", user.getId().toString(), "SUCCESS", Map.of("email", user.getEmail()));
    }

    public void loginSucceeded(User user) {
        record(user, "LOGIN", "USER", user.getId().toString(), "SUCCESS", Map.of("email", user.getEmail()));
    }

    public void loginFailed(String email) {
        record(null, email, "LOGIN", "USER", email, "FAILURE", Map.of("email", email));
    }

    public void refreshSucceeded(User user) {
        record(user, "REFRESH_TOKEN", "USER", user.getId().toString(), "SUCCESS", Map.of("email", user.getEmail()));
    }

    public void uploadCompleted(User actor, FileMetadata file, String uploadMode) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("fileName", file.getName());
        metadata.put("contentType", file.getContentType());
        metadata.put("fileSize", file.getFileSize());
        metadata.put("version", file.getVersion());
        metadata.put("uploadMode", uploadMode);
        record(actor, "UPLOAD_COMPLETED", "FILE", file.getId().toString(), "SUCCESS", metadata);
    }

    public void shareCreated(User actor, Share share) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("fileId", share.getFile().getId().toString());
        metadata.put("permission", share.getPermission().name());
        metadata.put("publicLink", share.isPublicLink());
        metadata.put("expiryDate", share.getExpiryDate());
        record(actor, "SHARE_CREATED", "SHARE", share.getId().toString(), "SUCCESS", metadata);
    }

    private void record(User actor, String action, String targetType, String targetId, String outcome, Map<String, Object> metadata) {
        record(actor, actor == null ? null : actor.getEmail(), action, targetType, targetId, outcome, metadata);
    }

    private void record(
            User actor,
            String actorEmail,
            String action,
            String targetType,
            String targetId,
            String outcome,
            Map<String, Object> metadata
    ) {
        eventPublisher.publishAudit(new AuditEvent(
                actor == null ? null : actor.getId(),
                actorEmail,
                action,
                targetType,
                targetId,
                outcome,
                currentIpAddress(),
                metadata,
                Instant.now()
        ));
    }

    private String currentIpAddress() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return clientIpResolver.resolve(request);
        }
        return null;
    }
}
