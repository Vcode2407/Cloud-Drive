package com.clouddrive.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clouddrive.audit.AuditService;
import com.clouddrive.config.CloudDriveProperties;
import com.clouddrive.domain.entity.FileMetadata;
import com.clouddrive.domain.entity.FileVersion;
import com.clouddrive.domain.entity.UploadSession;
import com.clouddrive.domain.entity.User;
import com.clouddrive.domain.enums.Role;
import com.clouddrive.domain.enums.UploadStatus;
import com.clouddrive.event.CloudDriveEventPublisher;
import com.clouddrive.mapper.CloudDriveMapper;
import com.clouddrive.repository.FileMetadataRepository;
import com.clouddrive.repository.FileVersionRepository;
import com.clouddrive.repository.FolderRepository;
import com.clouddrive.repository.ShareRepository;
import com.clouddrive.repository.UploadSessionRepository;
import com.clouddrive.repository.UserRepository;
import com.clouddrive.service.impl.FileServiceImpl;
import com.clouddrive.storage.StorageService;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class FileServiceImplTest {

    @Mock
    private FileMetadataRepository fileMetadataRepository;

    @Mock
    private FileVersionRepository fileVersionRepository;

    @Mock
    private FolderRepository folderRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ShareRepository shareRepository;

    @Mock
    private UploadSessionRepository uploadSessionRepository;

    @Mock
    private StorageService storageService;

    @Mock
    private SearchService searchService;

    @Mock
    private CloudDriveEventPublisher eventPublisher;

    @Mock
    private AuditService auditService;

    private FileServiceImpl fileService;
    private UUID ownerId;
    private User owner;

    @BeforeEach
    void setUp() {
        ownerId = UUID.randomUUID();
        owner = User.builder()
                .id(ownerId)
                .email("owner@example.com")
                .password("hash")
                .role(Role.USER)
                .build();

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

        fileService = new FileServiceImpl(
                fileMetadataRepository,
                fileVersionRepository,
                folderRepository,
                userRepository,
                shareRepository,
                uploadSessionRepository,
                storageService,
                new HashService(),
                searchService,
                new CloudDriveMapper(),
                properties,
                eventPublisher,
                auditService
        );
    }

    @Test
    void uploadStoresNewObjectAndCreatesInitialVersion() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "hello.txt", "text/plain", "hello".getBytes());
        when(userRepository.findById(ownerId)).thenReturn(Optional.of(owner));
        when(fileMetadataRepository.findFirstByHashAndDeletedFalse(any())).thenReturn(Optional.empty());
        when(fileMetadataRepository.save(any(FileMetadata.class))).thenAnswer(invocation -> {
            FileMetadata metadata = invocation.getArgument(0);
            metadata.setId(UUID.randomUUID());
            return metadata;
        });
        when(fileVersionRepository.save(any(FileVersion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = fileService.upload(ownerId, file, null);

        assertThat(response.name()).isEqualTo("hello.txt");
        assertThat(response.version()).isEqualTo(1);
        assertThat(response.hash()).isEqualTo("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824");
        verify(storageService).putObject(any(), any(InputStream.class), eq(5L), eq("text/plain"));
        verify(fileVersionRepository).save(any(FileVersion.class));
        verify(searchService).index(any(FileMetadata.class));
    }

    @Test
    void uploadReusesExistingObjectWhenHashAlreadyExists() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "copy.txt", "text/plain", "hello".getBytes());
        FileMetadata existing = FileMetadata.builder()
                .id(UUID.randomUUID())
                .owner(owner)
                .name("hello.txt")
                .s3Key("users/existing/hello.txt")
                .fileSize(5)
                .hash("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824")
                .contentType("text/plain")
                .version(1)
                .build();

        when(userRepository.findById(ownerId)).thenReturn(Optional.of(owner));
        when(fileMetadataRepository.findFirstByHashAndDeletedFalse(existing.getHash())).thenReturn(Optional.of(existing));
        when(fileMetadataRepository.save(any(FileMetadata.class))).thenAnswer(invocation -> {
            FileMetadata metadata = invocation.getArgument(0);
            metadata.setId(UUID.randomUUID());
            return metadata;
        });
        when(fileVersionRepository.save(any(FileVersion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        fileService.upload(ownerId, file, null);

        ArgumentCaptor<FileMetadata> metadataCaptor = ArgumentCaptor.forClass(FileMetadata.class);
        verify(fileMetadataRepository).save(metadataCaptor.capture());
        assertThat(metadataCaptor.getValue().getS3Key()).isEqualTo("users/existing/hello.txt");
        verify(storageService, never()).putObject(any(), any(InputStream.class), anyLong(), any());
    }

    @Test
    void completeResumableUploadVerifiesStoredObjectChecksum() {
        UUID uploadSessionId = UUID.randomUUID();
        UploadSession session = UploadSession.builder()
                .id(uploadSessionId)
                .owner(owner)
                .fileName("hello.txt")
                .contentType("text/plain")
                .totalSize(5)
                .uploadedBytes(5)
                .s3Key("users/upload/hello.txt")
                .s3UploadId("s3-upload")
                .checksumSha256("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824")
                .status(UploadStatus.IN_PROGRESS)
                .partEtags(new HashMap<>(java.util.Map.of(1, "etag-1")))
                .build();
        when(uploadSessionRepository.findByIdAndOwnerId(uploadSessionId, ownerId)).thenReturn(Optional.of(session));
        when(storageService.getObjectStream("users/upload/hello.txt"))
                .thenReturn(new ByteArrayInputStream("hello".getBytes()));
        when(fileMetadataRepository.findFirstByHashAndDeletedFalse(session.getChecksumSha256())).thenReturn(Optional.empty());
        when(fileMetadataRepository.save(any(FileMetadata.class))).thenAnswer(invocation -> {
            FileMetadata metadata = invocation.getArgument(0);
            metadata.setId(UUID.randomUUID());
            return metadata;
        });
        when(fileVersionRepository.save(any(FileVersion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(uploadSessionRepository.save(any(UploadSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = fileService.completeResumableUpload(ownerId, uploadSessionId);

        assertThat(response.hash()).isEqualTo(session.getChecksumSha256());
        verify(storageService).completeMultipartUpload(eq("users/upload/hello.txt"), eq("s3-upload"), any());
        verify(searchService).index(any(FileMetadata.class));
    }
}
