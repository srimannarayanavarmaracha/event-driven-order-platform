package com.srimannarayana.commerce.inventory.repository;

import com.srimannarayana.commerce.inventory.domain.ReservationRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationRecordRepository extends JpaRepository<ReservationRecord, Long> {
    Optional<ReservationRecord> findByOrderId(Long orderId);
}
