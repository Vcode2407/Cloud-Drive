package com.clouddrive.repository;

import com.clouddrive.domain.entity.Folder;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FolderRepository extends JpaRepository<Folder, UUID> {

    Optional<Folder> findByIdAndOwnerIdAndDeletedFalse(UUID id, UUID ownerId);

    List<Folder> findByOwnerIdAndParentFolderIdAndDeletedFalse(UUID ownerId, UUID parentFolderId);

    boolean existsByOwnerIdAndParentFolderIdAndNameIgnoreCaseAndDeletedFalse(UUID ownerId, UUID parentFolderId, String name);

    boolean existsByOwnerIdAndParentFolderIsNullAndNameIgnoreCaseAndDeletedFalse(UUID ownerId, String name);
}
