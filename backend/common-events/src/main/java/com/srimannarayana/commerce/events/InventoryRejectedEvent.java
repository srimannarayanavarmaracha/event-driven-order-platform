package com.srimannarayana.commerce.events;

import java.time.Instant;
import java.util.UUID;

public record InventoryRejectedEvent(
    UUID eventId,
    Long orderId,
    String sku,
    String reason,
    Instant occurredAt
) {}
