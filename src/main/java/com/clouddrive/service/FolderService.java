package com.clouddrive.service;

import com.clouddrive.dto.folder.CreateFolderRequest;
import com.clouddrive.dto.folder.FolderResponse;
import com.clouddrive.dto.folder.UpdateFolderRequest;
import java.util.UUID;

public interface FolderService {

    FolderResponse create(UUID ownerId, CreateFolderRequest request);

    FolderResponse get(UUID ownerId, UUID folderId);

    FolderResponse update(UUID ownerId, UUID folderId, UpdateFolderRequest request);

    void delete(UUID ownerId, UUID folderId);
}
