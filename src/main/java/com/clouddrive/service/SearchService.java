package com.clouddrive.service;

import com.clouddrive.domain.entity.FileMetadata;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SearchService {

    void index(FileMetadata file);

    void remove(FileMetadata file);

    void removeById(UUID fileId);

    Page<FileMetadata> search(UUID ownerId, String query, String contentType, String ownerEmail, Pageable pageable);
}
