package com.sriman.commerce.order.web;

import com.sriman.commerce.order.domain.Order;
import com.sriman.commerce.order.domain.OutboxEvent;
import com.sriman.commerce.order.repository.OrderRepository;
import com.sriman.commerce.order.repository.OutboxEventRepository;
import com.sriman.commerce.order.service.OrderCommandService;
import com.sriman.commerce.order.service.OrderCommandService.CreateOrderCommand;
import com.sriman.commerce.order.service.OrderCommandService.CreateOrderResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class OrderController {

    public record CreateOrderRequest(
        @NotBlank @Email String customerEmail,
        @NotBlank String sku,
        @Min(1) int quantity,
        @NotNull @DecimalMin("0.01") BigDecimal unitPrice
    ) {}

    private final OrderCommandService commandService;
    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxRepository;

    public OrderController(
        OrderCommandService commandService,
        OrderRepository orderRepository,
        OutboxEventRepository outboxRepository
    ) {
        this.commandService = commandService;
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
    }

    @PostMapping("/orders")
    public ResponseEntity<Order> createOrder(
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateOrderRequest request
    ) {
        CreateOrderResult result = commandService.createOrder(
            idempotencyKey,
            new CreateOrderCommand(request.customerEmail(), request.sku(), request.quantity(), request.unitPrice())
        );
        return ResponseEntity
            .status(result.replayedFromIdempotency() ? HttpStatus.OK : HttpStatus.CREATED)
            .header("X-Idempotency-Replayed", String.valueOf(result.replayedFromIdempotency()))
            .body(result.order());
    }

    @GetMapping("/orders")
    public List<Order> listOrders() {
        return orderRepository.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/outbox")
    public List<OutboxEvent> listOutboxEvents() {
        return outboxRepository.findAllByOrderByCreatedAtDesc();
    }
}
