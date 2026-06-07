package com.clouddrive.event;

import com.clouddrive.config.CloudDriveProperties;
import com.clouddrive.event.model.AuditEvent;
import com.clouddrive.event.model.SearchIndexEvent;
import com.clouddrive.event.model.UploadCompletedEvent;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!local")
@RequiredArgsConstructor
public class RabbitCloudDriveEventPublisher implements CloudDriveEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitCloudDriveEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final CloudDriveProperties properties;

    @Override
    public void publishUploadCompleted(UploadCompletedEvent event) {
        publish(properties.events().uploadCompletedRoutingKey(), event);
    }

    @Override
    public void publishSearchIndex(SearchIndexEvent event) {
        publish(properties.events().searchIndexRoutingKey(), event);
    }

    @Override
    public void publishAudit(AuditEvent event) {
        publish(properties.events().auditRoutingKey(), event);
    }

    private void publish(String routingKey, Object event) {
        try {
            rabbitTemplate.convertAndSend(properties.events().exchange(), routingKey, event);
        } catch (AmqpException ex) {
            log.warn("Unable to publish CloudDrive event with routing key {}", routingKey, ex);
        }
    }
}
