package com.sriman.commerce.inventory.service;

import com.sriman.commerce.inventory.domain.InventoryItem;
import com.sriman.commerce.inventory.repository.InventoryItemRepository;
import jakarta.persistence.OptimisticLockException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reserves stock using JPA @Version optimistic locking with bounded retries
 * to prevent overselling under concurrent order bursts.
 */
@Service
public class InventoryReservationService {

    private static final int MAX_RETRIES = 8;

    private final InventoryItemRepository repository;
    private final TransactionTemplate txTemplate;

    public record ReservationOutcome(boolean reserved, String reason, int remainingAvailable) {}

    public InventoryReservationService(
        InventoryItemRepository repository,
        PlatformTransactionManager txManager
    ) {
        this.repository = repository;
        this.txTemplate = new TransactionTemplate(txManager);
    }

    public ReservationOutcome reserveStock(String sku, int quantity) {
        if (quantity <= 0) {
            return new ReservationOutcome(false, "Quantity must be positive", 0);
        }

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                ReservationOutcome outcome = txTemplate.execute(status -> doReserve(sku, quantity));
                if (outcome != null) {
                    return outcome;
                }
            } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
                if (attempt == MAX_RETRIES) {
                    return new ReservationOutcome(false, "High contention retry budget exceeded", 0);
                }
            }
        }
        return new ReservationOutcome(false, "Reservation failed", 0);
    }

    private ReservationOutcome doReserve(String sku, int quantity) {
        InventoryItem item = repository.findBySku(sku).orElse(null);
        if (item == null) {
            return new ReservationOutcome(false, "Unknown SKU: " + sku, 0);
        }
        if (item.getAvailableQty() < quantity) {
            return new ReservationOutcome(false, "Insufficient stock for SKU: " + sku, item.getAvailableQty());
        }
        item.setAvailableQty(item.getAvailableQty() - quantity);
        item.setReservedQty(item.getReservedQty() + quantity);
        repository.saveAndFlush(item);
        return new ReservationOutcome(true, "RESERVED", item.getAvailableQty());
    }
}
