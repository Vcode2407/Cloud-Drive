package com.clouddrive.config;

import java.net.URI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
@Profile("!local")
public class S3Config {

    @Bean
    S3Client s3Client(CloudDriveProperties properties) {
        CloudDriveProperties.Storage storage = properties.storage();
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(storage.region()))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(storage.pathStyleAccess())
                        .build());

        if (StringUtils.hasText(storage.endpoint())) {
            builder.endpointOverride(URI.create(storage.endpoint()));
        }

        return builder.build();
    }

    @Bean
    S3Presigner s3Presigner(CloudDriveProperties properties) {
        CloudDriveProperties.Storage storage = properties.storage();
        var builder = S3Presigner.builder()
                .region(Region.of(storage.region()))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(storage.pathStyleAccess())
                        .build());

        String presignEndpoint = StringUtils.hasText(storage.publicEndpoint())
                ? storage.publicEndpoint()
                : storage.endpoint();
        if (StringUtils.hasText(presignEndpoint)) {
            builder.endpointOverride(URI.create(presignEndpoint));
        }

        return builder.build();
    }
}
