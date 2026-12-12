package com.srimannarayana.commerce.order.repository;

import com.srimannarayana.commerce.order.domain.OutboxEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {
    List<OutboxEvent> findTop50ByPublishedFalseOrderByCreatedAtAsc();
    List<OutboxEvent> findAllByOrderByCreatedAtDesc();
}
