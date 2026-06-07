package com.clouddrive.service.impl;

import com.clouddrive.domain.entity.FileMetadata;
import com.clouddrive.repository.FileMetadataRepository;
import com.clouddrive.service.SearchService;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@Profile("local")
@RequiredArgsConstructor
public class NoopSearchServiceImpl implements SearchService {

    private final FileMetadataRepository fileMetadataRepository;

    @Override
    public void index(FileMetadata file) {
        // Local startup profile does not require an Elasticsearch server.
    }

    @Override
    public void remove(FileMetadata file) {
        // Local startup profile does not require an Elasticsearch server.
    }

    @Override
    public void removeById(UUID fileId) {
        // Local startup profile does not require an Elasticsearch server.
    }

    @Override
    public Page<FileMetadata> search(UUID ownerId, String query, String contentType, String ownerEmail, Pageable pageable) {
        List<FileMetadata> matches = fileMetadataRepository.findAll().stream()
                .filter(file -> file.getOwner().getId().equals(ownerId))
                .filter(file -> !file.isDeleted())
                .filter(file -> matchesContentType(file, contentType))
                .filter(file -> matchesOwnerEmail(file, ownerEmail))
                .filter(file -> matchesQuery(file, query))
                .sorted(Comparator.comparing(FileMetadata::getUpdatedAt).reversed())
                .toList();

        int start = (int) Math.min(pageable.getOffset(), matches.size());
        int end = Math.min(start + pageable.getPageSize(), matches.size());
        return new PageImpl<>(matches.subList(start, end), pageable, matches.size());
    }

    private boolean matchesContentType(FileMetadata file, String contentType) {
        return !StringUtils.hasText(contentType) || file.getContentType().equalsIgnoreCase(contentType);
    }

    private boolean matchesOwnerEmail(FileMetadata file, String ownerEmail) {
        return !StringUtils.hasText(ownerEmail) || contains(file.getOwner().getEmail(), ownerEmail);
    }

    private boolean matchesQuery(FileMetadata file, String query) {
        if (!StringUtils.hasText(query)) {
            return true;
        }
        return contains(file.getName(), query)
                || contains(file.getContentType(), query)
                || contains(file.getOwner().getEmail(), query)
                || (file.getFolder() != null && contains(file.getFolder().getName(), query));
    }

    private boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }
}
