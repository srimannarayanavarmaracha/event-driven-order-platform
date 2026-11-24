package com.sriman.commerce.order.service;

import com.sriman.commerce.events.KafkaTopics;
import com.sriman.commerce.events.OrderCreatedEvent;
import com.sriman.commerce.order.domain.IdempotencyRecord;
import com.sriman.commerce.order.domain.Order;
import com.sriman.commerce.order.domain.OrderStatus;
import com.sriman.commerce.order.domain.OutboxEvent;
import com.sriman.commerce.order.repository.IdempotencyRecordRepository;
import com.sriman.commerce.order.repository.OrderRepository;
import com.sriman.commerce.order.repository.OutboxEventRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/**
 * Guarantees exactly-once order creation semantics via Idempotency-Key deduplication
 * and atomic persistence of Order + OutboxEvent in a single ACID transaction.
 */
@Service
public class OrderCommandService {

    public record CreateOrderCommand(String customerEmail, String sku, int quantity, BigDecimal unitPrice) {}
    public record CreateOrderResult(Order order, boolean replayedFromIdempotency) {}

    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxRepository;
    private final IdempotencyRecordRepository idempotencyRepository;
    private final ObjectMapper objectMapper;

    public OrderCommandService(
        OrderRepository orderRepository,
        OutboxEventRepository outboxRepository,
        IdempotencyRecordRepository idempotencyRepository,
        ObjectMapper objectMapper
    ) {
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CreateOrderResult createOrder(String idempotencyKey, CreateOrderCommand cmd) {
        String requestHash = sha256(cmd.customerEmail() + "|" + cmd.sku() + "|" + cmd.quantity() + "|" + cmd.unitPrice());

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<IdempotencyRecord> existing = idempotencyRepository.findById(idempotencyKey.trim());
            if (existing.isPresent()) {
                IdempotencyRecord rec = existing.get();
                if (!rec.getRequestHash().equals(requestHash)) {
                    throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Idempotency-Key reused with different request payload"
                    );
                }
                Order existingOrder = orderRepository.findById(rec.getOrderId())
                    .orElseThrow(() -> new IllegalStateException("Missing order for idempotency record"));
                return new CreateOrderResult(existingOrder, true);
            }
        }

        Order order = new Order();
        order.setCustomerEmail(cmd.customerEmail().trim());
        order.setSku(cmd.sku().trim());
        order.setQuantity(cmd.quantity());
        order.setTotalAmount(cmd.unitPrice().multiply(BigDecimal.valueOf(cmd.quantity())));
        order.setStatus(OrderStatus.PENDING_INVENTORY);
        Order savedOrder = orderRepository.save(order);

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyRecord rec = new IdempotencyRecord();
            rec.setIdempotencyKey(idempotencyKey.trim());
            rec.setRequestHash(requestHash);
            rec.setOrderId(savedOrder.getId());
            idempotencyRepository.save(rec);
        }

        OrderCreatedEvent event = new OrderCreatedEvent(
            UUID.randomUUID(),
            savedOrder.getId(),
            savedOrder.getCustomerEmail(),
            savedOrder.getSku(),
            savedOrder.getQuantity(),
            savedOrder.getTotalAmount(),
            Instant.now()
        );

        OutboxEvent outbox = new OutboxEvent();
        outbox.setAggregateType("Order");
        outbox.setAggregateId(String.valueOf(savedOrder.getId()));
        outbox.setTopic(KafkaTopics.ORDER_CREATED);
        outbox.setPayloadJson(objectMapper.writeValueAsString(event));
        outboxRepository.save(outbox);

        return new CreateOrderResult(savedOrder, false);
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute request hash", ex);
        }
    }
}
