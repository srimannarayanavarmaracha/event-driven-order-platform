package com.srimannarayana.commerce.inventory.web;

import com.srimannarayana.commerce.inventory.domain.InventoryItem;
import com.srimannarayana.commerce.inventory.repository.InventoryItemRepository;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {
    private final InventoryItemRepository repository;

    public InventoryController(InventoryItemRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<InventoryItem> listAll() {
        return repository.findAll();
    }
}
