package com.clouddrive.event;

import com.clouddrive.event.model.UploadCompletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!local")
public class UploadCompletedEventListener {

    private static final Logger log = LoggerFactory.getLogger(UploadCompletedEventListener.class);

    @RabbitListener(queues = "${cloud-drive.events.upload-completed-queue}")
    public void handle(UploadCompletedEvent event) {
        log.info(
                "UploadCompleted event fileId={} ownerId={} mode={} size={} version={}",
                event.fileId(),
                event.ownerId(),
                event.uploadMode(),
                event.fileSize(),
                event.version()
        );
    }
}
