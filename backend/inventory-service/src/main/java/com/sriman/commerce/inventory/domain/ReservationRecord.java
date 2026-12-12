package com.sriman.commerce.inventory.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "reservation_records", indexes = {
    @Index(name = "uk_reservation_order_id", columnList = "orderId", unique = true)
})
public class ReservationRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long orderId;

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private boolean reserved;

    @Column(nullable = false, length = 255)
    private String reason;

    @Column(nullable = false)
    private int remainingAvailable;

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public boolean isReserved() { return reserved; }
    public void setReserved(boolean reserved) { this.reserved = reserved; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public int getRemainingAvailable() { return remainingAvailable; }
    public void setRemainingAvailable(int remainingAvailable) { this.remainingAvailable = remainingAvailable; }
}
