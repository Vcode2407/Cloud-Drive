package com.clouddrive.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.beans.factory.annotation.Qualifier;

@EnableRabbit
@Configuration
@Profile("!local")
public class EventPipelineConfig {

    @Bean
    DirectExchange cloudDriveEventsExchange(CloudDriveProperties properties) {
        return new DirectExchange(properties.events().exchange(), true, false);
    }

    @Bean
    Queue uploadCompletedQueue(CloudDriveProperties properties) {
        return new Queue(properties.events().uploadCompletedQueue(), true);
    }

    @Bean
    Queue searchIndexQueue(CloudDriveProperties properties) {
        return new Queue(properties.events().searchIndexQueue(), true);
    }

    @Bean
    Queue auditQueue(CloudDriveProperties properties) {
        return new Queue(properties.events().auditQueue(), true);
    }

    @Bean
    Binding uploadCompletedBinding(
            DirectExchange cloudDriveEventsExchange,
            @Qualifier("uploadCompletedQueue") Queue uploadCompletedQueue,
            CloudDriveProperties properties
    ) {
        return BindingBuilder.bind(uploadCompletedQueue)
                .to(cloudDriveEventsExchange)
                .with(properties.events().uploadCompletedRoutingKey());
    }

    @Bean
    Binding searchIndexBinding(
            DirectExchange cloudDriveEventsExchange,
            @Qualifier("searchIndexQueue") Queue searchIndexQueue,
            CloudDriveProperties properties
    ) {
        return BindingBuilder.bind(searchIndexQueue)
                .to(cloudDriveEventsExchange)
                .with(properties.events().searchIndexRoutingKey());
    }

    @Bean
    Binding auditBinding(
            DirectExchange cloudDriveEventsExchange,
            @Qualifier("auditQueue") Queue auditQueue,
            CloudDriveProperties properties
    ) {
        return BindingBuilder.bind(auditQueue)
                .to(cloudDriveEventsExchange)
                .with(properties.events().auditRoutingKey());
    }

    @Bean
    MessageConverter rabbitMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
