package com.clouddrive.service.impl;

import com.clouddrive.domain.entity.Folder;
import com.clouddrive.domain.entity.User;
import com.clouddrive.dto.folder.CreateFolderRequest;
import com.clouddrive.dto.folder.FolderResponse;
import com.clouddrive.dto.folder.UpdateFolderRequest;
import com.clouddrive.exception.ConflictException;
import com.clouddrive.exception.ResourceNotFoundException;
import com.clouddrive.mapper.CloudDriveMapper;
import com.clouddrive.repository.FolderRepository;
import com.clouddrive.repository.UserRepository;
import com.clouddrive.service.FolderService;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FolderServiceImpl implements FolderService {

    private final FolderRepository folderRepository;
    private final UserRepository userRepository;
    private final CloudDriveMapper mapper;

    @Override
    @Transactional
    public FolderResponse create(UUID ownerId, CreateFolderRequest request) {
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Owner not found"));
        Folder parent = resolveParent(ownerId, request.parentFolderId());
        validateUniqueName(ownerId, request.parentFolderId(), request.name());

        Folder folder = folderRepository.save(Folder.builder()
                .name(request.name().trim())
                .owner(owner)
                .parentFolder(parent)
                .build());
        return mapper.toFolderResponse(folder);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "folders", key = "#ownerId + ':' + #folderId")
    public FolderResponse get(UUID ownerId, UUID folderId) {
        return mapper.toFolderResponse(findOwnedFolder(ownerId, folderId));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = "folders", key = "#ownerId + ':' + #folderId")
    public FolderResponse update(UUID ownerId, UUID folderId, UpdateFolderRequest request) {
        Folder folder = findOwnedFolder(ownerId, folderId);
        UUID parentId = folder.getParentFolder() == null ? null : folder.getParentFolder().getId();
        if (!folder.getName().equalsIgnoreCase(request.name().trim())) {
            validateUniqueName(ownerId, parentId, request.name());
        }
        folder.setName(request.name().trim());
        return mapper.toFolderResponse(folderRepository.save(folder));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = "folders", key = "#ownerId + ':' + #folderId")
    public void delete(UUID ownerId, UUID folderId) {
        Folder folder = findOwnedFolder(ownerId, folderId);
        folder.setDeleted(true);
        folder.setDeletedAt(Instant.now());
        folderRepository.save(folder);
    }

    private Folder findOwnedFolder(UUID ownerId, UUID folderId) {
        return folderRepository.findByIdAndOwnerIdAndDeletedFalse(folderId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
    }

    private Folder resolveParent(UUID ownerId, UUID parentFolderId) {
        if (parentFolderId == null) {
            return null;
        }
        return findOwnedFolder(ownerId, parentFolderId);
    }

    private void validateUniqueName(UUID ownerId, UUID parentFolderId, String name) {
        boolean exists = parentFolderId == null
                ? folderRepository.existsByOwnerIdAndParentFolderIsNullAndNameIgnoreCaseAndDeletedFalse(ownerId, name)
                : folderRepository.existsByOwnerIdAndParentFolderIdAndNameIgnoreCaseAndDeletedFalse(ownerId, parentFolderId, name);
        if (exists) {
            throw new ConflictException("A folder with this name already exists in the target location");
        }
    }
}
