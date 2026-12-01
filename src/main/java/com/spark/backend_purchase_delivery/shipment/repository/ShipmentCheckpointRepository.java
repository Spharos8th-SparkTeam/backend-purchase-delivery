package com.spark.backend_purchase_delivery.shipment.repository;

import com.spark.backend_purchase_delivery.shipment.entity.ShipmentCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ShipmentCheckpointRepository extends JpaRepository<ShipmentCheckpoint, Long> {

    List<ShipmentCheckpoint> findByShipmentUuidOrderByOccurredAtAsc(UUID shipmentUuid);
}
