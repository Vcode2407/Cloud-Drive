package com.clouddrive.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.clouddrive.audit.AuditService;
import com.clouddrive.config.CloudDriveProperties;
import com.clouddrive.domain.entity.FileMetadata;
import com.clouddrive.domain.entity.User;
import com.clouddrive.domain.enums.PermissionType;
import com.clouddrive.domain.enums.Role;
import com.clouddrive.dto.share.ShareRequest;
import com.clouddrive.exception.BadRequestException;
import com.clouddrive.mapper.CloudDriveMapper;
import com.clouddrive.repository.FileMetadataRepository;
import com.clouddrive.repository.ShareRepository;
import com.clouddrive.repository.UserRepository;
import com.clouddrive.service.impl.ShareServiceImpl;
import com.clouddrive.storage.StorageService;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ShareServiceImplTest {

    @Mock
    private ShareRepository shareRepository;

    @Mock
    private FileMetadataRepository fileMetadataRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private StorageService storageService;

    @Mock
    private AuditService auditService;

    private ShareServiceImpl shareService;

    @BeforeEach
    void setUp() {
        CloudDriveProperties properties = new CloudDriveProperties(
                new CloudDriveProperties.Security("V1Q3NVRuTW9kbF9EZXZfU2VjcmV0X0tleV9DaGFuZ2VfTWVfSW5fUHJvZHVjdGlvbg==", Duration.ofMinutes(15), Duration.ofDays(7)),
                new CloudDriveProperties.Storage("bucket", "us-east-1", "", "", false),
                new CloudDriveProperties.Upload(10_000_000, List.of("text/plain")),
                new CloudDriveProperties.Sharing(Duration.ofDays(7)),
                new CloudDriveProperties.PresignedUpload(Duration.ofMinutes(15), Duration.ofHours(1)),
                new CloudDriveProperties.RateLimit(true, 600, Duration.ofMinutes(1), 1200, Duration.ofMinutes(1)),
                new CloudDriveProperties.Events(
                        "clouddrive.events",
                        "clouddrive.upload.completed",
                        "upload.completed",
                        "clouddrive.search.index",
                        "search.index",
                        "clouddrive.audit",
                        "audit"
                )
        );
        shareService = new ShareServiceImpl(
                shareRepository,
                fileMetadataRepository,
                userRepository,
                storageService,
                properties,
                new CloudDriveMapper(),
                auditService
        );
    }

    @Test
    void rejectsReadWritePublicLinks() {
        UUID ownerId = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        User owner = User.builder()
                .id(ownerId)
                .email("owner@example.com")
                .password("hash")
                .role(Role.USER)
                .build();
        FileMetadata file = FileMetadata.builder()
                .id(fileId)
                .owner(owner)
                .name("hello.txt")
                .s3Key("users/owner/hello.txt")
                .fileSize(5)
                .hash("hash")
                .contentType("text/plain")
                .version(1)
                .build();
        when(fileMetadataRepository.findByIdAndOwnerIdAndDeletedFalse(fileId, ownerId)).thenReturn(Optional.of(file));
        when(userRepository.findById(ownerId)).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> shareService.share(ownerId,
                new ShareRequest(fileId, null, PermissionType.READ_WRITE, true, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("read-only");
    }
}
