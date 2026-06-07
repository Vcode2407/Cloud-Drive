package com.clouddrive.repository;

import com.clouddrive.search.FileSearchDocument;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

public interface FileSearchRepository extends ElasticsearchRepository<FileSearchDocument, String> {
}
