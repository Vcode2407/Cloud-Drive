package com.clouddrive.service.impl;

import com.clouddrive.audit.AuditService;
import com.clouddrive.config.CloudDriveProperties;
import com.clouddrive.domain.entity.FileMetadata;
import com.clouddrive.domain.entity.Share;
import com.clouddrive.domain.entity.User;
import com.clouddrive.domain.enums.PermissionType;
import com.clouddrive.dto.file.FileDownload;
import com.clouddrive.dto.file.FileResponse;
import com.clouddrive.dto.share.ShareRequest;
import com.clouddrive.dto.share.ShareResponse;
import com.clouddrive.exception.BadRequestException;
import com.clouddrive.exception.ResourceNotFoundException;
import com.clouddrive.mapper.CloudDriveMapper;
import com.clouddrive.repository.FileMetadataRepository;
import com.clouddrive.repository.ShareRepository;
import com.clouddrive.repository.UserRepository;
import com.clouddrive.service.ShareService;
import com.clouddrive.storage.StorageService;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ShareServiceImpl implements ShareService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder TOKEN_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final ShareRepository shareRepository;
    private final FileMetadataRepository fileMetadataRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final CloudDriveProperties properties;
    private final CloudDriveMapper mapper;
    private final AuditService auditService;

    @Override
    @Transactional
    public ShareResponse share(UUID actorId, ShareRequest request) {
        FileMetadata file = fileMetadataRepository.findByIdAndOwnerIdAndDeletedFalse(request.fileId(), actorId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (request.publicLink() && request.permission() != PermissionType.READ_ONLY) {
            throw new BadRequestException("Public links must be read-only");
        }

        User sharedWith = null;
        if (!request.publicLink()) {
            if (request.sharedWithUserId() == null) {
                throw new BadRequestException("sharedWithUserId is required for private shares");
            }
            sharedWith = userRepository.findById(request.sharedWithUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Shared user not found"));
        }

        Instant expiryDate = request.expiryDate();
        if (request.publicLink() && expiryDate == null) {
            expiryDate = Instant.now().plus(properties.sharing().publicLinkTtl());
        }

        Share share = shareRepository.save(Share.builder()
                .file(file)
                .sharedBy(actor)
                .sharedWithUser(sharedWith)
                .permission(request.permission())
                .token(generateToken())
                .publicLink(request.publicLink())
                .expiryDate(expiryDate)
                .build());
        auditService.shareCreated(actor, share);
        return mapper.toShareResponse(share);
    }

    @Override
    @Transactional(readOnly = true)
    public FileResponse getSharedFile(String token) {
        return mapper.toFileResponse(resolveShare(token).getFile());
    }

    @Override
    @Transactional(readOnly = true)
    public FileDownload downloadSharedFile(String token) {
        FileMetadata file = resolveShare(token).getFile();
        return new FileDownload(file.getName(), file.getContentType(), storageService.getObject(file.getS3Key()));
    }

    private Share resolveShare(String token) {
        Share share = shareRepository.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Share link not found"));
        if (!share.isPublicLink()) {
            throw new ResourceNotFoundException("Share link not found");
        }
        if (share.getExpiryDate() != null && share.getExpiryDate().isBefore(Instant.now())) {
            throw new ResourceNotFoundException("Share link expired");
        }
        if (share.getFile().isDeleted()) {
            throw new ResourceNotFoundException("Shared file not found");
        }
        return share;
    }

    private String generateToken() {
        byte[] bytes = new byte[48];
        RANDOM.nextBytes(bytes);
        return TOKEN_ENCODER.encodeToString(bytes);
    }
}
