package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.CancelReason;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CancelReasonRepository extends JpaRepository<CancelReason, Long> {

    List<CancelReason> findAllByOrderBySortOrderAsc();

    boolean existsByReasonCode(String reasonCode);
}
