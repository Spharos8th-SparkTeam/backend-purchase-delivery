package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.PaymentAnomaly;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentAnomalyRepository extends JpaRepository<PaymentAnomaly, Long> {
}
