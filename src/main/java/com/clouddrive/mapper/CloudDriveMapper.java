package com.clouddrive.mapper;

import com.clouddrive.domain.entity.FileMetadata;
import com.clouddrive.domain.entity.FileVersion;
import com.clouddrive.domain.entity.Folder;
import com.clouddrive.domain.entity.Share;
import com.clouddrive.domain.entity.User;
import com.clouddrive.dto.file.FileResponse;
import com.clouddrive.dto.file.FileVersionResponse;
import com.clouddrive.dto.folder.FolderResponse;
import com.clouddrive.dto.share.ShareResponse;
import com.clouddrive.dto.user.UserResponse;
import org.springframework.stereotype.Component;

@Component
public class CloudDriveMapper {

    public UserResponse toUserResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getRole(), user.getCreatedAt());
    }

    public FolderResponse toFolderResponse(Folder folder) {
        return new FolderResponse(
                folder.getId(),
                folder.getName(),
                folder.getOwner().getId(),
                folder.getParentFolder() == null ? null : folder.getParentFolder().getId(),
                folder.isDeleted(),
                folder.getCreatedAt(),
                folder.getUpdatedAt()
        );
    }

    public FileResponse toFileResponse(FileMetadata file) {
        return new FileResponse(
                file.getId(),
                file.getName(),
                file.getOwner().getId(),
                file.getFolder() == null ? null : file.getFolder().getId(),
                file.getFileSize(),
                file.getHash(),
                file.getContentType(),
                file.getUploadStatus(),
                file.getVersion(),
                file.isDeleted(),
                file.getCreatedAt(),
                file.getUpdatedAt()
        );
    }

    public FileVersionResponse toFileVersionResponse(FileVersion version) {
        return new FileVersionResponse(
                version.getId(),
                version.getFile().getId(),
                version.getVersionNumber(),
                version.getFileSize(),
                version.getHash(),
                version.getContentType(),
                version.getCreatedAt()
        );
    }

    public ShareResponse toShareResponse(Share share) {
        return new ShareResponse(
                share.getId(),
                share.getFile().getId(),
                share.getSharedWithUser() == null ? null : share.getSharedWithUser().getId(),
                share.getPermission(),
                share.getToken(),
                share.isPublicLink(),
                share.getExpiryDate(),
                share.getCreatedAt()
        );
    }
}
