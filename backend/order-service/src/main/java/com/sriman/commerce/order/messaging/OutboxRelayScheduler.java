package com.sriman.commerce.order.messaging;

import com.sriman.commerce.order.domain.OutboxEvent;
import com.sriman.commerce.order.repository.OutboxEventRepository;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relays committed OutboxEvent rows to Apache Kafka asynchronously.
 */
@Component
@ConditionalOnProperty(name = "commerce.kafka.enabled", havingValue = "true")
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxEventRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxRelayScheduler(
        OutboxEventRepository outboxRepository,
        KafkaTemplate<String, String> kafkaTemplate
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelay = 1500)
    @Transactional
    public void relayPendingEvents() {
        List<OutboxEvent> batch = outboxRepository.findTop50ByPublishedFalseOrderByCreatedAtAsc();
        for (OutboxEvent event : batch) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayloadJson()).get();
                event.setPublished(true);
                event.setPublishedAt(Instant.now());
            } catch (Exception ex) {
                event.setRetryCount(event.getRetryCount() + 1);
                log.warn("Outbox relay failed for event {} (retry {}): {}", event.getId(), event.getRetryCount(), ex.getMessage());
            }
        }
    }
}
