package com.clouddrive.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "cloud-drive")
public record CloudDriveProperties(
        Security security,
        Storage storage,
        Upload upload,
        Sharing sharing,
        PresignedUpload presignedUpload,
        RateLimit rateLimit,
        Events events
) {
    public record Security(
            @NotBlank String jwtSecret,
            Duration accessTokenTtl,
            Duration refreshTokenTtl
    ) {
    }

    public record Storage(
            @NotBlank String bucket,
            @NotBlank String region,
            String endpoint,
            String publicEndpoint,
            boolean pathStyleAccess
    ) {
    }

    public record Upload(
            @Positive long maxFileSize,
            List<String> allowedContentTypes
    ) {
        public Upload {
            allowedContentTypes = allowedContentTypes == null ? new ArrayList<>() : List.copyOf(allowedContentTypes);
        }
    }

    public record Sharing(Duration publicLinkTtl) {
    }

    public record PresignedUpload(
            Duration defaultTtl,
            Duration maxTtl
    ) {
    }

    public record RateLimit(
            boolean enabled,
            @Positive int userCapacity,
            Duration userWindow,
            @Positive int ipCapacity,
            Duration ipWindow
    ) {
    }

    public record Events(
            @NotBlank String exchange,
            @NotBlank String uploadCompletedQueue,
            @NotBlank String uploadCompletedRoutingKey,
            @NotBlank String searchIndexQueue,
            @NotBlank String searchIndexRoutingKey,
            @NotBlank String auditQueue,
            @NotBlank String auditRoutingKey
    ) {
    }
}
