package com.clouddrive.event;

import com.clouddrive.event.model.SearchIndexEvent;
import com.clouddrive.event.model.SearchIndexOperation;
import com.clouddrive.repository.FileMetadataRepository;
import com.clouddrive.service.SearchService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!local")
@RequiredArgsConstructor
public class SearchIndexEventListener {

    private static final Logger log = LoggerFactory.getLogger(SearchIndexEventListener.class);

    private final FileMetadataRepository fileMetadataRepository;
    private final SearchService searchService;

    @RabbitListener(queues = "${cloud-drive.events.search-index-queue}")
    public void handle(SearchIndexEvent event) {
        if (event.operation() == SearchIndexOperation.DELETE) {
            searchService.removeById(event.fileId());
            return;
        }

        fileMetadataRepository.findById(event.fileId())
                .filter(file -> !file.isDeleted())
                .ifPresentOrElse(
                        searchService::index,
                        () -> log.debug("Skipping search index event for missing or deleted file {}", event.fileId())
                );
    }
}
