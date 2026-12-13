package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.FailedPaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FailedPaymentEventRepository extends JpaRepository<FailedPaymentEvent, Long> {
}
