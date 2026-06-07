package com.clouddrive.service.impl;

import com.clouddrive.domain.entity.FileMetadata;
import com.clouddrive.repository.FileMetadataRepository;
import com.clouddrive.repository.FileSearchRepository;
import com.clouddrive.search.FileSearchDocument;
import com.clouddrive.service.SearchService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@Profile("!local")
@RequiredArgsConstructor
public class SearchServiceImpl implements SearchService {

    private static final Logger log = LoggerFactory.getLogger(SearchServiceImpl.class);

    private final FileSearchRepository fileSearchRepository;
    private final FileMetadataRepository fileMetadataRepository;
    private final ElasticsearchOperations elasticsearchOperations;

    @Override
    public void index(FileMetadata file) {
        try {
            fileSearchRepository.save(FileSearchDocument.builder()
                    .id(file.getId().toString())
                    .name(file.getName())
                    .contentType(file.getContentType())
                    .ownerId(file.getOwner().getId().toString())
                    .ownerEmail(file.getOwner().getEmail())
                    .folderId(file.getFolder() == null ? null : file.getFolder().getId().toString())
                    .folderName(file.getFolder() == null ? null : file.getFolder().getName())
                    .fileSize(file.getFileSize())
                    .hash(file.getHash())
                    .version(file.getVersion())
                    .updatedAt(file.getUpdatedAt())
                    .build());
        } catch (RuntimeException ex) {
            log.warn("Unable to index file {} in Elasticsearch", file.getId(), ex);
        }
    }

    @Override
    public void remove(FileMetadata file) {
        removeById(file.getId());
    }

    @Override
    public void removeById(UUID fileId) {
        try {
            fileSearchRepository.deleteById(fileId.toString());
        } catch (RuntimeException ex) {
            log.warn("Unable to remove file {} from Elasticsearch", fileId, ex);
        }
    }

    @Override
    public Page<FileMetadata> search(UUID ownerId, String query, String contentType, String ownerEmail, Pageable pageable) {
        NativeQuery nativeQuery = NativeQuery.builder()
                .withQuery(q -> q.bool(bool -> {
                    bool.filter(filter -> filter.term(term -> term.field("ownerId").value(ownerId.toString())));
                    if (StringUtils.hasText(query)) {
                        bool.must(must -> must.multiMatch(multi -> multi
                                .query(query)
                                .fields("name", "contentType", "folderName", "ownerEmail")));
                    }
                    if (StringUtils.hasText(contentType)) {
                        bool.filter(filter -> filter.term(term -> term.field("contentType").value(contentType)));
                    }
                    if (StringUtils.hasText(ownerEmail)) {
                        bool.filter(filter -> filter.match(match -> match.field("ownerEmail").query(ownerEmail)));
                    }
                    return bool;
                }))
                .withPageable(pageable)
                .build();

        SearchHits<FileSearchDocument> hits;
        try {
            hits = elasticsearchOperations.search(nativeQuery, FileSearchDocument.class);
        } catch (RuntimeException ex) {
            log.warn("Elasticsearch search failed", ex);
            return Page.empty(pageable);
        }

        List<UUID> ids = hits.getSearchHits().stream()
                .map(SearchHit::getContent)
                .map(FileSearchDocument::getId)
                .map(UUID::fromString)
                .toList();

        Map<UUID, FileMetadata> filesById = fileMetadataRepository.findAllById(ids).stream()
                .filter(file -> !file.isDeleted())
                .collect(Collectors.toMap(FileMetadata::getId, Function.identity(), (left, right) -> left, LinkedHashMap::new));

        List<FileMetadata> files = ids.stream()
                .map(filesById::get)
                .filter(file -> file != null && file.getOwner().getId().equals(ownerId))
                .toList();

        return new PageImpl<>(files, pageable, hits.getTotalHits());
    }
}
