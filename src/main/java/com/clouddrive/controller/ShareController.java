package com.clouddrive.controller;

import com.clouddrive.dto.share.ShareRequest;
import com.clouddrive.dto.share.ShareResponse;
import com.clouddrive.dto.file.FileResponse;
import com.clouddrive.security.AppUserPrincipal;
import com.clouddrive.service.ShareService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/share")
public class ShareController {

    private final ShareService shareService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ShareResponse share(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @Valid @RequestBody ShareRequest request
    ) {
        return shareService.share(principal.getId(), request);
    }

    @GetMapping("/{token}")
    public FileResponse getSharedFile(@PathVariable String token) {
        return shareService.getSharedFile(token);
    }

    @GetMapping("/{token}/download")
    public ResponseEntity<ByteArrayResource> downloadSharedFile(@PathVariable String token) {
        return FileController.downloadResponse(shareService.downloadSharedFile(token));
    }
}
