package com.srimannarayana.commerce.order.web;

import com.srimannarayana.commerce.order.domain.Order;
import com.srimannarayana.commerce.order.domain.OutboxEvent;
import com.srimannarayana.commerce.order.repository.OrderRepository;
import com.srimannarayana.commerce.order.repository.OutboxEventRepository;
import com.srimannarayana.commerce.order.service.OrderCommandService;
import com.srimannarayana.commerce.order.service.OrderCommandService.CreateOrderCommand;
import com.srimannarayana.commerce.order.service.OrderCommandService.CreateOrderResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class OrderController {
    public record CreateOrderRequest(
        @NotBlank @Email @Size(max = 150) String customerEmail,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._-]{0,63}") String sku,
        @Min(1) @Max(10000) int quantity,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal unitPrice
    ) {}

    public record OutboxEventView(UUID id, String aggregateId, String topic, boolean published,
                                  int retryCount, Instant createdAt, Instant publishedAt) {
        static OutboxEventView from(OutboxEvent event) {
            return new OutboxEventView(event.getId(), event.getAggregateId(), event.getTopic(),
                event.isPublished(), event.getRetryCount(), event.getCreatedAt(), event.getPublishedAt());
        }
    }

    private final OrderCommandService commandService;
    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxRepository;

    public OrderController(OrderCommandService commandService, OrderRepository orderRepository,
                           OutboxEventRepository outboxRepository) {
        this.commandService = commandService;
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
    }

    @PostMapping("/orders")
    public ResponseEntity<Order> createOrder(
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateOrderRequest request
    ) {
        CreateOrderResult result = commandService.createOrder(idempotencyKey,
            new CreateOrderCommand(request.customerEmail(), request.sku(), request.quantity(), request.unitPrice()));
        return ResponseEntity.status(result.replayedFromIdempotency() ? HttpStatus.OK : HttpStatus.CREATED)
            .header("X-Idempotency-Replayed", String.valueOf(result.replayedFromIdempotency()))
            .body(result.order());
    }

    @GetMapping("/orders")
    public List<Order> listOrders() {
        return orderRepository.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/outbox")
    public List<OutboxEventView> listOutboxEvents() {
        return outboxRepository.findAllByOrderByCreatedAtDesc().stream().map(OutboxEventView::from).toList();
    }
}
