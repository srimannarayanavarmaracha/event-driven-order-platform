package com.srimannarayana.commerce.events;

public final class KafkaTopics {
    private KafkaTopics() {}

    public static final String ORDER_CREATED = "order.created";
    public static final String INVENTORY_RESERVED = "inventory.reserved";
    public static final String INVENTORY_REJECTED = "inventory.rejected";
    public static final String ORDER_CREATED_DLQ = "order.created.dlq";
}
