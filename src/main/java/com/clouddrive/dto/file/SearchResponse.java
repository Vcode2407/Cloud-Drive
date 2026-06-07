package com.clouddrive.dto.file;

import java.util.List;

public record SearchResponse(
        List<FileResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
