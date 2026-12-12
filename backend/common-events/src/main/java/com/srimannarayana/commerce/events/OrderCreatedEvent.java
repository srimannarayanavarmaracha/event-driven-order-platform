package com.srimannarayana.commerce.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderCreatedEvent(
    UUID eventId,
    Long orderId,
    String customerEmail,
    String sku,
    int quantity,
    BigDecimal totalAmount,
    Instant occurredAt
) {}
