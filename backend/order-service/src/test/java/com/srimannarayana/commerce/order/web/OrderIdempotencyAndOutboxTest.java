package com.srimannarayana.commerce.order.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.srimannarayana.commerce.order.repository.OrderRepository;
import com.srimannarayana.commerce.order.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class OrderIdempotencyAndOutboxTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OutboxEventRepository outboxRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        outboxRepository.deleteAll();
        orderRepository.deleteAll();
    }

    @Test
    void duplicateIdempotencyKeyShouldReplayOriginalOrderWithoutDuplicateOutbox() throws Exception {
        String payload = """
            {
              "customerEmail": "buyer@bigtech.dev",
              "sku": "CLOUD-K8S-NODE",
              "quantity": 2,
              "unitPrice": 199.00
            }
            """;

        mockMvc.perform(post("/api/v1/orders")
                .header("Idempotency-Key", "idem-key-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isCreated())
            .andExpect(header().string("X-Idempotency-Replayed", "false"));

        mockMvc.perform(post("/api/v1/orders")
                .header("Idempotency-Key", "idem-key-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Idempotency-Replayed", "true"));

        assertEquals(1, orderRepository.count());
        assertEquals(1, outboxRepository.count());

        String alteredPayload = """
            {
              "customerEmail": "buyer@bigtech.dev",
              "sku": "CLOUD-K8S-NODE",
              "quantity": 5,
              "unitPrice": 199.00
            }
            """;

        mockMvc.perform(post("/api/v1/orders")
                .header("Idempotency-Key", "idem-key-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content(alteredPayload))
            .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/outbox"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1));
    }
}
