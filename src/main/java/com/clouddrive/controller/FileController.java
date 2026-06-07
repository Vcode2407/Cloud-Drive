package com.clouddrive.controller;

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
import com.clouddrive.security.AppUserPrincipal;
import com.clouddrive.service.FileService;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/files")
public class FileController {

    private final FileService fileService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FileResponse upload(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) UUID folderId
    ) {
        return fileService.upload(principal.getId(), file, folderId);
    }

    @GetMapping("/{id}")
    public FileResponse get(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id
    ) {
        return fileService.getMetadata(principal.getId(), id);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<ByteArrayResource> download(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id
    ) {
        return downloadResponse(fileService.download(principal.getId(), id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void softDelete(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id
    ) {
        fileService.softDelete(principal.getId(), id);
    }

    @PostMapping("/{id}/restore")
    public FileResponse restore(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id
    ) {
        return fileService.restore(principal.getId(), id);
    }

    @DeleteMapping("/{id}/permanent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void permanentlyDelete(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id
    ) {
        fileService.permanentlyDelete(principal.getId(), id);
    }

    @PutMapping("/{id}/rename")
    public FileResponse rename(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody RenameFileRequest request
    ) {
        return fileService.rename(principal.getId(), id, request);
    }

    @PutMapping("/{id}/move")
    public FileResponse move(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody MoveFileRequest request
    ) {
        return fileService.move(principal.getId(), id, request);
    }

    @GetMapping("/search")
    public SearchResponse search(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String contentType,
            @RequestParam(required = false) String ownerEmail,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return fileService.search(principal.getId(), q, contentType, ownerEmail, pageable);
    }

    @PostMapping(value = "/{id}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public FileResponse uploadNewVersion(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file
    ) {
        return fileService.uploadNewVersion(principal.getId(), id, file);
    }

    @PostMapping("/uploads/presigned")
    @ResponseStatus(HttpStatus.CREATED)
    public PresignedUploadResponse initiatePresignedUpload(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @Valid @RequestBody PresignedUploadRequest request
    ) {
        return fileService.initiatePresignedUpload(principal.getId(), request);
    }

    @PostMapping("/uploads/presigned/{uploadSessionId}/complete")
    public FileResponse completePresignedUpload(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID uploadSessionId
    ) {
        return fileService.completePresignedUpload(principal.getId(), uploadSessionId);
    }

    @GetMapping("/{id}/versions")
    public List<FileVersionResponse> versions(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id
    ) {
        return fileService.versions(principal.getId(), id);
    }

    @PostMapping("/{id}/versions/{versionNumber}/restore")
    public FileResponse restoreVersion(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID id,
            @PathVariable int versionNumber
    ) {
        return fileService.restoreVersion(principal.getId(), id, versionNumber);
    }

    @PostMapping("/uploads/resumable")
    @ResponseStatus(HttpStatus.CREATED)
    public InitiateUploadResponse initiateResumableUpload(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @Valid @RequestBody InitiateUploadRequest request
    ) {
        return fileService.initiateResumableUpload(principal.getId(), request);
    }

    @PutMapping(value = "/uploads/{uploadSessionId}/parts/{partNumber}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadPartResponse uploadPart(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID uploadSessionId,
            @PathVariable int partNumber,
            @RequestPart("chunk") MultipartFile chunk
    ) {
        return fileService.uploadPart(principal.getId(), uploadSessionId, partNumber, chunk);
    }

    @PostMapping("/uploads/{uploadSessionId}/complete")
    public FileResponse completeResumableUpload(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID uploadSessionId
    ) {
        return fileService.completeResumableUpload(principal.getId(), uploadSessionId);
    }

    @GetMapping("/uploads/{uploadSessionId}/progress")
    public UploadProgressResponse uploadProgress(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID uploadSessionId
    ) {
        return fileService.uploadProgress(principal.getId(), uploadSessionId);
    }

    @DeleteMapping("/uploads/{uploadSessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void abortResumableUpload(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable UUID uploadSessionId
    ) {
        fileService.abortResumableUpload(principal.getId(), uploadSessionId);
    }

    static ResponseEntity<ByteArrayResource> downloadResponse(FileDownload download) {
        ByteArrayResource resource = new ByteArrayResource(download.content());
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            mediaType = MediaType.parseMediaType(download.contentType());
        } catch (RuntimeException ignored) {
            // Fall back to binary download when stored content type is invalid.
        }

        return ResponseEntity.ok()
                .contentLength(download.content().length)
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(download.fileName(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(resource);
    }
}
