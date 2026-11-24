package com.sriman.commerce.inventory.web;

import com.sriman.commerce.inventory.domain.InventoryItem;
import com.sriman.commerce.inventory.repository.InventoryItemRepository;
import com.sriman.commerce.inventory.service.InventoryReservationService;
import com.sriman.commerce.inventory.service.InventoryReservationService.ReservationOutcome;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryItemRepository repository;
    private final InventoryReservationService reservationService;

    public InventoryController(
        InventoryItemRepository repository,
        InventoryReservationService reservationService
    ) {
        this.repository = repository;
        this.reservationService = reservationService;
    }

    @GetMapping
    public List<InventoryItem> listAll() {
        return repository.findAll();
    }

    @PostMapping("/{sku}/reserve")
    public ReservationOutcome reserve(@PathVariable String sku, @RequestParam(defaultValue = "1") int qty) {
        return reservationService.reserveStock(sku, qty);
    }
}
