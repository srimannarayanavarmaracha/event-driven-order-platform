package com.srimannarayana.commerce.events;

import java.time.Instant;
import java.util.UUID;

public record InventoryReservedEvent(
    UUID eventId,
    Long orderId,
    String sku,
    int quantityReserved,
    Instant occurredAt
) {}
