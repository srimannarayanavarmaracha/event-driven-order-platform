package com.srimannarayana.commerce.inventory.service;

import com.srimannarayana.commerce.inventory.domain.InventoryItem;
import com.srimannarayana.commerce.inventory.domain.ReservationRecord;
import com.srimannarayana.commerce.inventory.repository.InventoryItemRepository;
import com.srimannarayana.commerce.inventory.repository.ReservationRecordRepository;
import jakarta.persistence.OptimisticLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reserves stock using optimistic locking and records the outcome by order ID.
 * The persisted outcome makes Kafka redelivery idempotent for a given order.
 */
@Service
public class InventoryReservationService {
    private static final int MAX_RETRIES = 8;

    private final InventoryItemRepository repository;
    private final ReservationRecordRepository reservationRepository;
    private final TransactionTemplate txTemplate;

    public record ReservationOutcome(boolean reserved, String reason, int remainingAvailable) {}

    public InventoryReservationService(InventoryItemRepository repository,
        ReservationRecordRepository reservationRepository, PlatformTransactionManager txManager) {
        this.repository = repository;
        this.reservationRepository = reservationRepository;
        this.txTemplate = new TransactionTemplate(txManager);
    }

    public ReservationOutcome reserveStock(String sku, int quantity) {
        if (quantity <= 0) return new ReservationOutcome(false, "Quantity must be positive", 0);
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                ReservationOutcome outcome = txTemplate.execute(status -> doReserve(sku, quantity));
                if (outcome != null) return outcome;
            } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
                if (attempt == MAX_RETRIES) {
                    return new ReservationOutcome(false, "High contention retry budget exceeded", 0);
                }
            }
        }
        return new ReservationOutcome(false, "Reservation failed", 0);
    }

    public ReservationOutcome reserveForOrder(Long orderId, String sku, int quantity) {
        if (quantity <= 0) return new ReservationOutcome(false, "Quantity must be positive", 0);
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                ReservationOutcome outcome = txTemplate.execute(status -> {
                    var previous = reservationRepository.findByOrderId(orderId);
                    if (previous.isPresent()) return toOutcome(previous.get());

                    ReservationOutcome result = doReserve(sku, quantity);
                    ReservationRecord record = new ReservationRecord();
                    record.setOrderId(orderId);
                    record.setSku(sku);
                    record.setQuantity(quantity);
                    record.setReserved(result.reserved());
                    record.setReason(result.reason());
                    record.setRemainingAvailable(result.remainingAvailable());
                    reservationRepository.saveAndFlush(record);
                    return result;
                });
                if (outcome != null) return outcome;
            } catch (ObjectOptimisticLockingFailureException | OptimisticLockException |
                     DataIntegrityViolationException ex) {
                // A competing delivery may have committed the unique order reservation.
                var committed = reservationRepository.findByOrderId(orderId);
                if (committed.isPresent()) return toOutcome(committed.get());
                if (attempt == MAX_RETRIES) throw ex;
            }
        }
        return new ReservationOutcome(false, "Reservation failed", 0);
    }

    private ReservationOutcome toOutcome(ReservationRecord record) {
        return new ReservationOutcome(record.isReserved(), record.getReason(), record.getRemainingAvailable());
    }

    private ReservationOutcome doReserve(String sku, int quantity) {
        InventoryItem item = repository.findBySku(sku).orElse(null);
        if (item == null) return new ReservationOutcome(false, "Unknown SKU", 0);
        if (item.getAvailableQty() < quantity) {
            return new ReservationOutcome(false, "Insufficient stock", item.getAvailableQty());
        }
        item.setAvailableQty(item.getAvailableQty() - quantity);
        item.setReservedQty(item.getReservedQty() + quantity);
        repository.saveAndFlush(item);
        return new ReservationOutcome(true, "RESERVED", item.getAvailableQty());
    }
}
