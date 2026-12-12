package com.srimannarayana.commerce.order.messaging;

import com.srimannarayana.commerce.events.InventoryRejectedEvent;
import com.srimannarayana.commerce.events.InventoryReservedEvent;
import com.srimannarayana.commerce.events.KafkaTopics;
import com.srimannarayana.commerce.order.domain.OrderStatus;
import com.srimannarayana.commerce.order.repository.OrderRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name = "commerce.kafka.enabled", havingValue = "true")
public class InventoryOutcomeConsumer {

    private final OrderRepository orderRepository;
    private final ObjectMapper objectMapper;

    public InventoryOutcomeConsumer(OrderRepository orderRepository, ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_RESERVED, groupId = "order-service-group")
    @Transactional
    public void onInventoryReserved(String payload) throws Exception {
        InventoryReservedEvent event = objectMapper.readValue(payload, InventoryReservedEvent.class);
        orderRepository.findById(event.orderId()).ifPresent(order -> {
            order.setStatus(OrderStatus.CONFIRMED);
            order.setStatusReason("Inventory reserved for SKU " + event.sku());
        });
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_REJECTED, groupId = "order-service-group")
    @Transactional
    public void onInventoryRejected(String payload) throws Exception {
        InventoryRejectedEvent event = objectMapper.readValue(payload, InventoryRejectedEvent.class);
        orderRepository.findById(event.orderId()).ifPresent(order -> {
            order.setStatus(OrderStatus.REJECTED);
            order.setStatusReason(event.reason());
        });
    }
}
