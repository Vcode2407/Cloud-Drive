package com.clouddrive.service;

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
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

public interface FileService {

    FileResponse upload(UUID ownerId, MultipartFile file, UUID folderId);

    FileResponse uploadNewVersion(UUID ownerId, UUID fileId, MultipartFile file);

    PresignedUploadResponse initiatePresignedUpload(UUID ownerId, PresignedUploadRequest request);

    FileResponse completePresignedUpload(UUID ownerId, UUID uploadSessionId);

    FileResponse getMetadata(UUID userId, UUID fileId);

    FileDownload download(UUID userId, UUID fileId);

    FileResponse rename(UUID userId, UUID fileId, RenameFileRequest request);

    FileResponse move(UUID ownerId, UUID fileId, MoveFileRequest request);

    void softDelete(UUID ownerId, UUID fileId);

    FileResponse restore(UUID ownerId, UUID fileId);

    void permanentlyDelete(UUID ownerId, UUID fileId);

    List<FileVersionResponse> versions(UUID ownerId, UUID fileId);

    FileResponse restoreVersion(UUID ownerId, UUID fileId, int versionNumber);

    SearchResponse search(UUID ownerId, String query, String contentType, String ownerEmail, Pageable pageable);

    InitiateUploadResponse initiateResumableUpload(UUID ownerId, InitiateUploadRequest request);

    UploadPartResponse uploadPart(UUID ownerId, UUID uploadSessionId, int partNumber, MultipartFile chunk);

    FileResponse completeResumableUpload(UUID ownerId, UUID uploadSessionId);

    UploadProgressResponse uploadProgress(UUID ownerId, UUID uploadSessionId);

    void abortResumableUpload(UUID ownerId, UUID uploadSessionId);
}
