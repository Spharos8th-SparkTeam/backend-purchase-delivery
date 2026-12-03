package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.CancelReason;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CancelReasonRepository extends JpaRepository<CancelReason, Long> {

    List<CancelReason> findAllByOrderBySortOrderAsc();

    Optional<CancelReason> findByReasonCode(String reasonCode);
}
