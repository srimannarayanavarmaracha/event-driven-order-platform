package com.srimannarayana.commerce.order.service;

import com.srimannarayana.commerce.events.KafkaTopics;
import com.srimannarayana.commerce.events.OrderCreatedEvent;
import com.srimannarayana.commerce.order.domain.IdempotencyRecord;
import com.srimannarayana.commerce.order.domain.Order;
import com.srimannarayana.commerce.order.domain.OrderStatus;
import com.srimannarayana.commerce.order.domain.OutboxEvent;
import com.srimannarayana.commerce.order.repository.IdempotencyRecordRepository;
import com.srimannarayana.commerce.order.repository.OrderRepository;
import com.srimannarayana.commerce.order.repository.OutboxEventRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
public class OrderCommandService {
    public record CreateOrderCommand(String customerEmail, String sku, int quantity, BigDecimal unitPrice) {}
    public record CreateOrderResult(Order order, boolean replayedFromIdempotency) {}

    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxRepository;
    private final IdempotencyRecordRepository idempotencyRepository;
    private final ObjectMapper objectMapper;

    public OrderCommandService(OrderRepository orderRepository, OutboxEventRepository outboxRepository,
        IdempotencyRecordRepository idempotencyRepository, ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public synchronized CreateOrderResult createOrder(String idempotencyKey, CreateOrderCommand cmd) {
        String email = cmd.customerEmail().trim().toLowerCase(Locale.ROOT);
        String sku = cmd.sku().trim().toUpperCase(Locale.ROOT);
        BigDecimal price = cmd.unitPrice().stripTrailingZeros();
        String canonicalRequest = objectMapper.writeValueAsString(
            new CreateOrderCommand(email, sku, cmd.quantity(), price));
        String requestHash = sha256(canonicalRequest);
        String key = normalizeKey(idempotencyKey);

        if (key != null) {
            Optional<IdempotencyRecord> existing = idempotencyRepository.findById(key);
            if (existing.isPresent()) {
                IdempotencyRecord record = existing.get();
                if (!record.getRequestHash().equals(requestHash)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency-Key reused with a different request payload");
                }
                Order previous = orderRepository.findById(record.getOrderId())
                    .orElseThrow(() -> new IllegalStateException("Missing order for idempotency record"));
                return new CreateOrderResult(previous, true);
            }
        }

        Order order = new Order();
        order.setCustomerEmail(email);
        order.setSku(sku);
        order.setQuantity(cmd.quantity());
        order.setTotalAmount(price.multiply(BigDecimal.valueOf(cmd.quantity())));
        order.setStatus(OrderStatus.PENDING_INVENTORY);
        Order saved = orderRepository.save(order);

        if (key != null) {
            IdempotencyRecord record = new IdempotencyRecord();
            record.setIdempotencyKey(key);
            record.setRequestHash(requestHash);
            record.setOrderId(saved.getId());
            idempotencyRepository.saveAndFlush(record);
        }

        OrderCreatedEvent event = new OrderCreatedEvent(UUID.randomUUID(), saved.getId(), saved.getCustomerEmail(),
            saved.getSku(), saved.getQuantity(), saved.getTotalAmount(), Instant.now());
        OutboxEvent outbox = new OutboxEvent();
        outbox.setAggregateType("Order");
        outbox.setAggregateId(String.valueOf(saved.getId()));
        outbox.setTopic(KafkaTopics.ORDER_CREATED);
        outbox.setPayloadJson(objectMapper.writeValueAsString(event));
        outboxRepository.save(outbox);
        return new CreateOrderResult(saved, false);
    }

    private String normalizeKey(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String key = raw.trim();
        if (key.length() > 128 || !key.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Idempotency-Key must contain 1-128 safe ASCII characters");
        }
        return key;
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute request hash", ex);
        }
    }
}
