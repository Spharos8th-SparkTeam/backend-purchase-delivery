package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {
}
