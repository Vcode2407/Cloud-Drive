package com.clouddrive.repository;

import com.clouddrive.domain.entity.FileMetadata;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FileMetadataRepository extends JpaRepository<FileMetadata, UUID> {

    Optional<FileMetadata> findByIdAndOwnerIdAndDeletedFalse(UUID id, UUID ownerId);

    Optional<FileMetadata> findFirstByHashAndDeletedFalse(String hash);

    List<FileMetadata> findByOwnerIdAndFolderIdAndDeletedFalse(UUID ownerId, UUID folderId);

    long countByS3Key(String s3Key);

    @Query("""
            select f from FileMetadata f
            left join Share s on s.file = f
            where f.id = :fileId
              and f.deleted = false
              and (
                f.owner.id = :userId
                or (s.sharedWithUser.id = :userId and (s.expiryDate is null or s.expiryDate > current_timestamp))
              )
            """)
    Optional<FileMetadata> findReadableFile(@Param("fileId") UUID fileId, @Param("userId") UUID userId);

    @Query("""
            select f from FileMetadata f
            left join Share s on s.file = f
            where f.id = :fileId
              and f.deleted = false
              and (
                f.owner.id = :userId
                or (
                  s.sharedWithUser.id = :userId
                  and s.permission = com.clouddrive.domain.enums.PermissionType.READ_WRITE
                  and (s.expiryDate is null or s.expiryDate > current_timestamp)
                )
              )
            """)
    Optional<FileMetadata> findWritableFile(@Param("fileId") UUID fileId, @Param("userId") UUID userId);
}
