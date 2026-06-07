package com.clouddrive.event;

import com.clouddrive.event.model.AuditEvent;
import com.clouddrive.event.model.SearchIndexEvent;
import com.clouddrive.event.model.UploadCompletedEvent;

public interface CloudDriveEventPublisher {

    void publishUploadCompleted(UploadCompletedEvent event);

    void publishSearchIndex(SearchIndexEvent event);

    void publishAudit(AuditEvent event);
}
