package com.srimannarayana.commerce.inventory.service;

import static org.junit.jupiter.api.Assertions.*;

import com.srimannarayana.commerce.inventory.domain.InventoryItem;
import com.srimannarayana.commerce.inventory.repository.InventoryItemRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class InventoryConcurrencyTest {
    @Autowired
    private InventoryReservationService reservationService;
    @Autowired
    private InventoryItemRepository repository;

    @Test
    void optimisticLockingShouldPreventOversellingUnderConcurrentBurst() throws Exception {
        InventoryItem item = new InventoryItem();
        item.setSku("CONCURRENT-SKU-1");
        item.setProductName("Concurrency Test SKU");
        item.setAvailableQty(5);
        item.setReservedQty(0);
        item.setUnitPrice(new BigDecimal("100.00"));
        repository.save(item);

        int threads = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    if (reservationService.reserveStock("CONCURRENT-SKU-1", 1).reserved()) {
                        successCount.incrementAndGet();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        for (Future<?> future : futures) future.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        InventoryItem updated = repository.findBySku("CONCURRENT-SKU-1").orElseThrow();
        assertEquals(5, successCount.get());
        assertEquals(0, updated.getAvailableQty());
        assertEquals(5, updated.getReservedQty());
    }

    @Test
    void redeliveredOrderEventMustNotReserveInventoryTwice() {
        InventoryItem item = new InventoryItem();
        item.setSku("IDEMPOTENT-SKU-1");
        item.setProductName("Idempotency Test SKU");
        item.setAvailableQty(10);
        item.setReservedQty(0);
        item.setUnitPrice(new BigDecimal("10.00"));
        repository.save(item);

        var first = reservationService.reserveForOrder(90001L, "IDEMPOTENT-SKU-1", 3);
        var replay = reservationService.reserveForOrder(90001L, "IDEMPOTENT-SKU-1", 3);

        assertTrue(first.reserved());
        assertEquals(first, replay);
        InventoryItem updated = repository.findBySku("IDEMPOTENT-SKU-1").orElseThrow();
        assertEquals(7, updated.getAvailableQty());
        assertEquals(3, updated.getReservedQty());
    }
}
