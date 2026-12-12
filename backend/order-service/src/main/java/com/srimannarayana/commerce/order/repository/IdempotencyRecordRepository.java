package com.srimannarayana.commerce.order.repository;

import com.srimannarayana.commerce.order.domain.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, String> {}
