package com.sriman.commerce.inventory.service;

import static org.junit.jupiter.api.Assertions.*;

import com.sriman.commerce.inventory.domain.InventoryItem;
import com.sriman.commerce.inventory.repository.InventoryItemRepository;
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
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        InventoryItem updated = repository.findBySku("CONCURRENT-SKU-1").orElseThrow();
        assertEquals(5, successCount.get(), "Exactly 5 concurrent reservations must succeed");
        assertEquals(0, updated.getAvailableQty());
        assertEquals(5, updated.getReservedQty());
    }
}
