package com.spark.backend_purchase_delivery.shipment.repository;

import com.spark.backend_purchase_delivery.shipment.entity.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    Optional<Shipment> findByTradeUuid(UUID tradeUuid);
}
