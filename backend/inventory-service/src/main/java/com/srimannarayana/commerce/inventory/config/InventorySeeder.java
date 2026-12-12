package com.srimannarayana.commerce.inventory.config;

import com.srimannarayana.commerce.inventory.domain.InventoryItem;
import com.srimannarayana.commerce.inventory.repository.InventoryItemRepository;
import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class InventorySeeder {

    @Bean
    CommandLineRunner seedInventory(InventoryItemRepository repository) {
        return args -> {
            if (repository.count() == 0) {
                seed(repository, "CLOUD-K8S-NODE", "Managed Kubernetes Worker Node", 25, new BigDecimal("199.00"));
                seed(repository, "PGVECTOR-CLUSTER", "Managed PostgreSQL + pgvector Cluster", 15, new BigDecimal("299.00"));
                seed(repository, "GPU-INFERENCE-PACK", "AI Inference Compute Pack", 8, new BigDecimal("899.00"));
            }
        };
    }

    private void seed(InventoryItemRepository repo, String sku, String name, int qty, BigDecimal price) {
        InventoryItem item = new InventoryItem();
        item.setSku(sku);
        item.setProductName(name);
        item.setAvailableQty(qty);
        item.setReservedQty(0);
        item.setUnitPrice(price);
        repo.save(item);
    }
}
