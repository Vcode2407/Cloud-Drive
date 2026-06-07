package com.clouddrive.event;

import com.clouddrive.event.model.AuditEvent;
import com.clouddrive.event.model.SearchIndexEvent;
import com.clouddrive.event.model.UploadCompletedEvent;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
@RequiredArgsConstructor
public class LocalCloudDriveEventPublisher implements CloudDriveEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LocalCloudDriveEventPublisher.class);

    @Override
    public void publishUploadCompleted(UploadCompletedEvent event) {
        log.debug("Local upload completed event: {}", event);
    }

    @Override
    public void publishSearchIndex(SearchIndexEvent event) {
        log.debug("Local search index event: {}", event);
    }

    @Override
    public void publishAudit(AuditEvent event) {
        log.info("AUDIT {}", event);
    }
}
