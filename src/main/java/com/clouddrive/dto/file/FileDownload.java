package com.clouddrive.dto.file;

public record FileDownload(
        String fileName,
        String contentType,
        byte[] content
) {
}
