package com.srimannarayana.commerce.inventory.messaging;

import com.srimannarayana.commerce.events.*;
import com.srimannarayana.commerce.inventory.service.InventoryReservationService;
import com.srimannarayana.commerce.inventory.service.InventoryReservationService.ReservationOutcome;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name = "commerce.kafka.enabled", havingValue = "true")
public class OrderEventsConsumer {
    private static final Logger log = LoggerFactory.getLogger(OrderEventsConsumer.class);
    private final InventoryReservationService reservationService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OrderEventsConsumer(InventoryReservationService reservationService,
        KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.reservationService = reservationService;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @RetryableTopic(attempts = "3", dltTopicSuffix = ".dlq")
    @KafkaListener(topics = KafkaTopics.ORDER_CREATED, groupId = "inventory-service-group")
    public void onOrderCreated(String payload) throws Exception {
        OrderCreatedEvent event = objectMapper.readValue(payload, OrderCreatedEvent.class);
        ReservationOutcome outcome = reservationService.reserveForOrder(
            event.orderId(), event.sku(), event.quantity());
        if (outcome.reserved()) {
            InventoryReservedEvent response = new InventoryReservedEvent(
                UUID.randomUUID(), event.orderId(), event.sku(), event.quantity(), Instant.now());
            kafkaTemplate.send(KafkaTopics.INVENTORY_RESERVED, String.valueOf(event.orderId()),
                objectMapper.writeValueAsString(response)).get();
        } else {
            InventoryRejectedEvent response = new InventoryRejectedEvent(
                UUID.randomUUID(), event.orderId(), event.sku(), outcome.reason(), Instant.now());
            kafkaTemplate.send(KafkaTopics.INVENTORY_REJECTED, String.valueOf(event.orderId()),
                objectMapper.writeValueAsString(response)).get();
        }
    }

    @DltHandler
    public void handleDlq(String payload) {
        log.error("Order event moved to DLQ; payloadBytes={}",
            payload.getBytes(StandardCharsets.UTF_8).length);
    }
}
