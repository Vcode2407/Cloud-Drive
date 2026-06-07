package com.clouddrive.service.impl;

import com.clouddrive.audit.AuditService;
import com.clouddrive.config.CloudDriveProperties;
import com.clouddrive.domain.entity.FileMetadata;
import com.clouddrive.domain.entity.FileVersion;
import com.clouddrive.domain.entity.Folder;
import com.clouddrive.domain.entity.UploadSession;
import com.clouddrive.domain.entity.User;
import com.clouddrive.domain.enums.UploadStatus;
import com.clouddrive.dto.file.FileDownload;
import com.clouddrive.dto.file.FileResponse;
import com.clouddrive.dto.file.FileVersionResponse;
import com.clouddrive.dto.file.MoveFileRequest;
import com.clouddrive.dto.file.RenameFileRequest;
import com.clouddrive.dto.file.SearchResponse;
import com.clouddrive.dto.upload.InitiateUploadRequest;
import com.clouddrive.dto.upload.InitiateUploadResponse;
import com.clouddrive.dto.upload.PresignedUploadRequest;
import com.clouddrive.dto.upload.PresignedUploadResponse;
import com.clouddrive.dto.upload.UploadPartResponse;
import com.clouddrive.dto.upload.UploadProgressResponse;
import com.clouddrive.exception.BadRequestException;
import com.clouddrive.exception.ForbiddenException;
import com.clouddrive.exception.ResourceNotFoundException;
import com.clouddrive.event.CloudDriveEventPublisher;
import com.clouddrive.event.model.SearchIndexEvent;
import com.clouddrive.event.model.SearchIndexOperation;
import com.clouddrive.event.model.UploadCompletedEvent;
import com.clouddrive.mapper.CloudDriveMapper;
import com.clouddrive.repository.FileMetadataRepository;
import com.clouddrive.repository.FileVersionRepository;
import com.clouddrive.repository.FolderRepository;
import com.clouddrive.repository.ShareRepository;
import com.clouddrive.repository.UploadSessionRepository;
import com.clouddrive.repository.UserRepository;
import com.clouddrive.service.FileService;
import com.clouddrive.service.HashService;
import com.clouddrive.service.SearchService;
import com.clouddrive.storage.StorageService;
import io.micrometer.core.annotation.Timed;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class FileServiceImpl implements FileService {

    private static final String PRESIGNED_PUT_UPLOAD_ID = "PRESIGNED_PUT";

    private final FileMetadataRepository fileMetadataRepository;
    private final FileVersionRepository fileVersionRepository;
    private final FolderRepository folderRepository;
    private final UserRepository userRepository;
    private final ShareRepository shareRepository;
    private final UploadSessionRepository uploadSessionRepository;
    private final StorageService storageService;
    private final HashService hashService;
    private final SearchService searchService;
    private final CloudDriveMapper mapper;
    private final CloudDriveProperties properties;
    private final CloudDriveEventPublisher eventPublisher;
    private final AuditService auditService;

    @Override
    @Transactional
    @Timed(value = "clouddrive.upload.latency", extraTags = {"mode", "direct"})
    public FileResponse upload(UUID ownerId, MultipartFile file, UUID folderId) {
        validateMultipartFile(file);
        User owner = findUser(ownerId);
        Folder folder = resolveFolder(ownerId, folderId);
        String hash = hash(file);
        String s3Key = reusableS3Key(hash);

        if (!StringUtils.hasText(s3Key)) {
            s3Key = newObjectKey(ownerId, originalFileName(file));
            putObject(s3Key, file);
        }

        FileMetadata saved = fileMetadataRepository.save(FileMetadata.builder()
                .name(originalFileName(file))
                .owner(owner)
                .folder(folder)
                .s3Key(s3Key)
                .fileSize(file.getSize())
                .hash(hash)
                .contentType(contentType(file))
                .uploadStatus(UploadStatus.COMPLETED)
                .version(1)
                .build());
        saveVersion(saved);
        searchService.index(saved);
        publishUploadCompleted(saved, "direct");
        return mapper.toFileResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    @Timed(value = "clouddrive.upload.latency", extraTags = {"mode", "version"})
    public FileResponse uploadNewVersion(UUID ownerId, UUID fileId, MultipartFile file) {
        validateMultipartFile(file);
        FileMetadata metadata = findWritableFile(ownerId, fileId);
        String hash = hash(file);
        String s3Key = reusableS3Key(hash);
        if (!StringUtils.hasText(s3Key)) {
            s3Key = newObjectKey(metadata.getOwner().getId(), originalFileName(file));
            putObject(s3Key, file);
        }

        metadata.setName(originalFileName(file));
        metadata.setS3Key(s3Key);
        metadata.setFileSize(file.getSize());
        metadata.setHash(hash);
        metadata.setContentType(contentType(file));
        metadata.setUploadStatus(UploadStatus.COMPLETED);
        metadata.setVersion(metadata.getVersion() + 1);
        FileMetadata saved = fileMetadataRepository.save(metadata);
        saveVersion(saved);
        searchService.index(saved);
        publishUploadCompleted(saved, "version");
        return mapper.toFileResponse(saved);
    }

    @Override
    @Transactional
    @Timed(value = "clouddrive.upload.latency", extraTags = {"mode", "presigned-init"})
    public PresignedUploadResponse initiatePresignedUpload(UUID ownerId, PresignedUploadRequest request) {
        validateSize(request.totalSize());
        validateContentType(request.contentType());
        String fileName = cleanFileName(request.fileName());
        User owner = findUser(ownerId);
        Folder folder = resolveFolder(ownerId, request.folderId());
        String s3Key = newObjectKey(ownerId, fileName);
        Duration ttl = presignedUploadTtl(request.expiresInSeconds());
        Instant expiresAt = Instant.now().plus(ttl);

        UploadSession session = uploadSessionRepository.save(UploadSession.builder()
                .owner(owner)
                .folder(folder)
                .fileName(fileName)
                .contentType(request.contentType())
                .totalSize(request.totalSize())
                .uploadedBytes(0)
                .s3Key(s3Key)
                .s3UploadId(PRESIGNED_PUT_UPLOAD_ID)
                .checksumSha256(request.checksumSha256().toLowerCase())
                .status(UploadStatus.INITIATED)
                .build());

        return new PresignedUploadResponse(
                session.getId(),
                session.getS3Key(),
                storageService.createPresignedPutUrl(s3Key, request.contentType(), ttl),
                "PUT",
                Map.of("Content-Type", request.contentType()),
                expiresAt
        );
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    @Timed(value = "clouddrive.upload.latency", extraTags = {"mode", "presigned-complete"})
    public FileResponse completePresignedUpload(UUID ownerId, UUID uploadSessionId) {
        UploadSession session = findUploadSession(ownerId, uploadSessionId);
        if (!PRESIGNED_PUT_UPLOAD_ID.equals(session.getS3UploadId())) {
            throw new BadRequestException("Upload session was not created for presigned upload");
        }
        if (session.getStatus() == UploadStatus.COMPLETED) {
            throw new BadRequestException("Upload session is already completed");
        }

        long storedSize = storedObjectSize(session.getS3Key());
        if (storedSize != session.getTotalSize()) {
            session.setStatus(UploadStatus.FAILED);
            uploadSessionRepository.save(session);
            throw new BadRequestException("Uploaded object size does not match declared total size");
        }

        String hash = hashStoredObject(session.getS3Key());
        if (!hash.equals(session.getChecksumSha256())) {
            storageService.deleteObject(session.getS3Key());
            session.setStatus(UploadStatus.FAILED);
            uploadSessionRepository.save(session);
            throw new BadRequestException("Upload checksum does not match uploaded content");
        }
        String s3Key = dedupeMultipartObject(hash, session.getS3Key());

        FileMetadata file = fileMetadataRepository.save(FileMetadata.builder()
                .name(session.getFileName())
                .owner(session.getOwner())
                .folder(session.getFolder())
                .s3Key(s3Key)
                .fileSize(session.getTotalSize())
                .hash(hash)
                .contentType(session.getContentType())
                .uploadStatus(UploadStatus.COMPLETED)
                .version(1)
                .build());
        saveVersion(file);
        session.setUploadedBytes(session.getTotalSize());
        session.setStatus(UploadStatus.COMPLETED);
        uploadSessionRepository.save(session);
        searchService.index(file);
        publishUploadCompleted(file, "presigned");
        return mapper.toFileResponse(file);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "fileMetadata", key = "#userId + ':' + #fileId")
    public FileResponse getMetadata(UUID userId, UUID fileId) {
        return mapper.toFileResponse(findReadableFile(userId, fileId));
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "fileContent", key = "#userId + ':' + #fileId")
    public FileDownload download(UUID userId, UUID fileId) {
        FileMetadata file = findReadableFile(userId, fileId);
        return new FileDownload(file.getName(), file.getContentType(), storageService.getObject(file.getS3Key()));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    public FileResponse rename(UUID userId, UUID fileId, RenameFileRequest request) {
        FileMetadata file = fileMetadataRepository.findWritableFile(fileId, userId)
                .orElseThrow(() -> new ForbiddenException("Write access is required"));
        file.setName(request.name().trim());
        FileMetadata saved = fileMetadataRepository.save(file);
        searchService.index(saved);
        publishSearchIndex(saved, SearchIndexOperation.INDEX);
        return mapper.toFileResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    public FileResponse move(UUID ownerId, UUID fileId, MoveFileRequest request) {
        FileMetadata file = findOwnedActiveFile(ownerId, fileId);
        file.setFolder(resolveFolder(ownerId, request.folderId()));
        FileMetadata saved = fileMetadataRepository.save(file);
        searchService.index(saved);
        publishSearchIndex(saved, SearchIndexOperation.INDEX);
        return mapper.toFileResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    public void softDelete(UUID ownerId, UUID fileId) {
        FileMetadata file = findOwnedActiveFile(ownerId, fileId);
        file.setDeleted(true);
        file.setDeletedAt(Instant.now());
        fileMetadataRepository.save(file);
        searchService.remove(file);
        publishSearchIndex(file, SearchIndexOperation.DELETE);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    public FileResponse restore(UUID ownerId, UUID fileId) {
        FileMetadata file = fileMetadataRepository.findById(fileId)
                .filter(metadata -> metadata.getOwner().getId().equals(ownerId))
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        file.setDeleted(false);
        file.setDeletedAt(null);
        FileMetadata saved = fileMetadataRepository.save(file);
        searchService.index(saved);
        publishSearchIndex(saved, SearchIndexOperation.INDEX);
        return mapper.toFileResponse(saved);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    public void permanentlyDelete(UUID ownerId, UUID fileId) {
        FileMetadata file = fileMetadataRepository.findById(fileId)
                .filter(metadata -> metadata.getOwner().getId().equals(ownerId))
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));

        boolean lastReference = fileMetadataRepository.countByS3Key(file.getS3Key()) <= 1;
        shareRepository.deleteByFileId(fileId);
        fileVersionRepository.deleteByFileId(fileId);
        fileMetadataRepository.delete(file);
        searchService.remove(file);
        publishSearchIndex(file, SearchIndexOperation.DELETE);

        if (lastReference) {
            storageService.deleteObject(file.getS3Key());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<FileVersionResponse> versions(UUID ownerId, UUID fileId) {
        findOwnedActiveFile(ownerId, fileId);
        return fileVersionRepository.findByFileIdOrderByVersionNumberDesc(fileId).stream()
                .map(mapper::toFileVersionResponse)
                .toList();
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    public FileResponse restoreVersion(UUID ownerId, UUID fileId, int versionNumber) {
        FileMetadata file = findOwnedActiveFile(ownerId, fileId);
        FileVersion version = fileVersionRepository.findByFileIdAndVersionNumber(fileId, versionNumber)
                .orElseThrow(() -> new ResourceNotFoundException("File version not found"));

        file.setS3Key(version.getS3Key());
        file.setFileSize(version.getFileSize());
        file.setHash(version.getHash());
        file.setContentType(version.getContentType());
        file.setVersion(file.getVersion() + 1);
        FileMetadata saved = fileMetadataRepository.save(file);
        saveVersion(saved);
        searchService.index(saved);
        publishUploadCompleted(saved, "version-restore");
        return mapper.toFileResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    @Timed(value = "clouddrive.search.latency")
    public SearchResponse search(UUID ownerId, String query, String contentType, String ownerEmail, Pageable pageable) {
        Page<FileMetadata> page = searchService.search(ownerId, query, contentType, ownerEmail, pageable);
        return new SearchResponse(
                page.getContent().stream().map(mapper::toFileResponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    @Override
    @Transactional
    @Timed(value = "clouddrive.upload.latency", extraTags = {"mode", "resumable-init"})
    public InitiateUploadResponse initiateResumableUpload(UUID ownerId, InitiateUploadRequest request) {
        validateSize(request.totalSize());
        validateContentType(request.contentType());
        User owner = findUser(ownerId);
        Folder folder = resolveFolder(ownerId, request.folderId());
        String s3Key = newObjectKey(ownerId, request.fileName());
        String s3UploadId = storageService.initiateMultipartUpload(s3Key, request.contentType());

        UploadSession session = uploadSessionRepository.save(UploadSession.builder()
                .owner(owner)
                .folder(folder)
                .fileName(cleanFileName(request.fileName()))
                .contentType(request.contentType())
                .totalSize(request.totalSize())
                .uploadedBytes(0)
                .s3Key(s3Key)
                .s3UploadId(s3UploadId)
                .checksumSha256(request.checksumSha256().toLowerCase())
                .status(UploadStatus.INITIATED)
                .build());
        return new InitiateUploadResponse(session.getId(), session.getS3Key(), session.getTotalSize());
    }

    @Override
    @Transactional
    public UploadPartResponse uploadPart(UUID ownerId, UUID uploadSessionId, int partNumber, MultipartFile chunk) {
        if (partNumber < 1) {
            throw new BadRequestException("Part number must be positive");
        }
        if (chunk.isEmpty()) {
            throw new BadRequestException("Chunk must not be empty");
        }

        UploadSession session = findUploadSession(ownerId, uploadSessionId);
        if (session.getStatus() == UploadStatus.COMPLETED || session.getStatus() == UploadStatus.ABORTED) {
            throw new BadRequestException("Upload session is not accepting parts");
        }
        boolean replacingExistingPart = session.getPartEtags().containsKey(partNumber);
        if (!replacingExistingPart && session.getUploadedBytes() + chunk.getSize() > session.getTotalSize()) {
            throw new BadRequestException("Uploaded chunks exceed declared total size");
        }

        String eTag = uploadPartToStorage(session, partNumber, chunk);
        session.getPartEtags().put(partNumber, eTag);
        if (!replacingExistingPart) {
            session.setUploadedBytes(session.getUploadedBytes() + chunk.getSize());
        }
        session.setStatus(UploadStatus.IN_PROGRESS);
        UploadSession saved = uploadSessionRepository.save(session);

        return new UploadPartResponse(
                saved.getId(),
                partNumber,
                eTag,
                saved.getUploadedBytes(),
                progress(saved.getUploadedBytes(), saved.getTotalSize())
        );
    }

    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    @CacheEvict(cacheNames = {"fileMetadata", "fileContent"}, allEntries = true)
    @Timed(value = "clouddrive.upload.latency", extraTags = {"mode", "resumable-complete"})
    public FileResponse completeResumableUpload(UUID ownerId, UUID uploadSessionId) {
        UploadSession session = findUploadSession(ownerId, uploadSessionId);
        if (session.getPartEtags().isEmpty()) {
            throw new BadRequestException("Upload session has no uploaded parts");
        }
        if (session.getUploadedBytes() != session.getTotalSize()) {
            throw new BadRequestException("Upload session is incomplete");
        }

        storageService.completeMultipartUpload(session.getS3Key(), session.getS3UploadId(), session.getPartEtags());
        String hash = hashStoredObject(session.getS3Key());
        if (!hash.equals(session.getChecksumSha256())) {
            storageService.deleteObject(session.getS3Key());
            session.setStatus(UploadStatus.FAILED);
            uploadSessionRepository.save(session);
            throw new BadRequestException("Upload checksum does not match uploaded content");
        }
        String s3Key = dedupeMultipartObject(hash, session.getS3Key());

        FileMetadata file = fileMetadataRepository.save(FileMetadata.builder()
                .name(session.getFileName())
                .owner(session.getOwner())
                .folder(session.getFolder())
                .s3Key(s3Key)
                .fileSize(session.getTotalSize())
                .hash(hash)
                .contentType(session.getContentType())
                .uploadStatus(UploadStatus.COMPLETED)
                .version(1)
                .build());
        saveVersion(file);
        session.setUploadedBytes(session.getTotalSize());
        session.setStatus(UploadStatus.COMPLETED);
        uploadSessionRepository.save(session);
        searchService.index(file);
        publishUploadCompleted(file, "resumable");
        return mapper.toFileResponse(file);
    }

    @Override
    @Transactional(readOnly = true)
    public UploadProgressResponse uploadProgress(UUID ownerId, UUID uploadSessionId) {
        UploadSession session = findUploadSession(ownerId, uploadSessionId);
        return new UploadProgressResponse(
                session.getId(),
                session.getUploadedBytes(),
                session.getTotalSize(),
                progress(session.getUploadedBytes(), session.getTotalSize()),
                session.getStatus()
        );
    }

    @Override
    @Transactional
    public void abortResumableUpload(UUID ownerId, UUID uploadSessionId) {
        UploadSession session = findUploadSession(ownerId, uploadSessionId);
        if (session.getStatus() != UploadStatus.COMPLETED) {
            storageService.abortMultipartUpload(session.getS3Key(), session.getS3UploadId());
        }
        session.setStatus(UploadStatus.ABORTED);
        uploadSessionRepository.save(session);
    }

    private FileMetadata findReadableFile(UUID userId, UUID fileId) {
        return fileMetadataRepository.findReadableFile(fileId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
    }

    private FileMetadata findOwnedActiveFile(UUID ownerId, UUID fileId) {
        return fileMetadataRepository.findByIdAndOwnerIdAndDeletedFalse(fileId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
    }

    private FileMetadata findWritableFile(UUID userId, UUID fileId) {
        return fileMetadataRepository.findWritableFile(fileId, userId)
                .orElseThrow(() -> new ForbiddenException("Write access is required"));
    }

    private User findUser(UUID ownerId) {
        return userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private Folder resolveFolder(UUID ownerId, UUID folderId) {
        if (folderId == null) {
            return null;
        }
        return folderRepository.findByIdAndOwnerIdAndDeletedFalse(folderId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
    }

    private UploadSession findUploadSession(UUID ownerId, UUID uploadSessionId) {
        return uploadSessionRepository.findByIdAndOwnerId(uploadSessionId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Upload session not found"));
    }

    private void validateMultipartFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File must not be empty");
        }
        validateSize(file.getSize());
        validateContentType(contentType(file));
        cleanFileName(originalFileName(file));
    }

    private void validateSize(long size) {
        if (size > properties.upload().maxFileSize()) {
            throw new BadRequestException("File exceeds configured maximum size");
        }
    }

    private void validateContentType(String contentType) {
        List<String> allowedTypes = properties.upload().allowedContentTypes();
        if (!allowedTypes.isEmpty() && !allowedTypes.contains(contentType)) {
            throw new BadRequestException("Content type is not allowed");
        }
    }

    private String originalFileName(MultipartFile file) {
        return cleanFileName(StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "file");
    }

    private String cleanFileName(String name) {
        String clean = StringUtils.cleanPath(name).trim();
        if (!StringUtils.hasText(clean) || clean.contains("..")) {
            throw new BadRequestException("Invalid file name");
        }
        return clean;
    }

    private String contentType(MultipartFile file) {
        return StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";
    }

    private String hash(MultipartFile file) {
        try {
            return hashService.sha256(file.getInputStream());
        } catch (IOException ex) {
            throw new BadRequestException("Unable to read uploaded file");
        }
    }

    private void putObject(String s3Key, MultipartFile file) {
        try {
            storageService.putObject(s3Key, file.getInputStream(), file.getSize(), contentType(file));
        } catch (IOException ex) {
            throw new BadRequestException("Unable to upload file");
        }
    }

    private String hashStoredObject(String s3Key) {
        try (InputStream inputStream = storageService.getObjectStream(s3Key)) {
            return hashService.sha256(inputStream);
        } catch (IOException ex) {
            throw new BadRequestException("Unable to verify uploaded file checksum");
        }
    }

    private long storedObjectSize(String s3Key) {
        try {
            return storageService.objectSize(s3Key);
        } catch (RuntimeException ex) {
            throw new BadRequestException("Presigned object is not available in storage");
        }
    }

    private String uploadPartToStorage(UploadSession session, int partNumber, MultipartFile chunk) {
        try {
            return storageService.uploadPart(
                    session.getS3Key(),
                    session.getS3UploadId(),
                    partNumber,
                    chunk.getInputStream(),
                    chunk.getSize()
            );
        } catch (IOException ex) {
            throw new BadRequestException("Unable to upload chunk");
        }
    }

    private String reusableS3Key(String hash) {
        return fileMetadataRepository.findFirstByHashAndDeletedFalse(hash)
                .map(FileMetadata::getS3Key)
                .orElse(null);
    }

    private String dedupeMultipartObject(String hash, String uploadedKey) {
        String reusableKey = reusableS3Key(hash);
        if (StringUtils.hasText(reusableKey)) {
            storageService.deleteObject(uploadedKey);
            return reusableKey;
        }
        return uploadedKey;
    }

    private String newObjectKey(UUID ownerId, String fileName) {
        return "users/%s/%s/%s-%s".formatted(ownerId, LocalDate.now(), UUID.randomUUID(), cleanFileName(fileName));
    }

    private Duration presignedUploadTtl(Integer requestedSeconds) {
        Duration ttl = requestedSeconds == null
                ? properties.presignedUpload().defaultTtl()
                : Duration.ofSeconds(requestedSeconds);
        return ttl.compareTo(properties.presignedUpload().maxTtl()) > 0
                ? properties.presignedUpload().maxTtl()
                : ttl;
    }

    private void saveVersion(FileMetadata file) {
        fileVersionRepository.save(FileVersion.builder()
                .file(file)
                .versionNumber(file.getVersion())
                .s3Key(file.getS3Key())
                .fileSize(file.getFileSize())
                .hash(file.getHash())
                .contentType(file.getContentType())
                .build());
    }

    private void publishUploadCompleted(FileMetadata file, String uploadMode) {
        eventPublisher.publishUploadCompleted(new UploadCompletedEvent(
                file.getId(),
                file.getOwner().getId(),
                file.getS3Key(),
                file.getName(),
                file.getContentType(),
                file.getFileSize(),
                file.getHash(),
                file.getVersion(),
                uploadMode,
                Instant.now()
        ));
        publishSearchIndex(file, SearchIndexOperation.INDEX);
        auditService.uploadCompleted(file.getOwner(), file, uploadMode);
    }

    private void publishSearchIndex(FileMetadata file, SearchIndexOperation operation) {
        eventPublisher.publishSearchIndex(new SearchIndexEvent(file.getId(), operation, Instant.now()));
    }

    private double progress(long uploadedBytes, long totalSize) {
        if (totalSize <= 0) {
            return 0;
        }
        return Math.min(100.0, (uploadedBytes * 100.0) / totalSize);
    }
}
