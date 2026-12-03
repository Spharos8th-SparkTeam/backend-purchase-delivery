package com.spark.backend_purchase_delivery.shipment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Entity
@Table(name = "shipment_checkpoint")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShipmentCheckpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "shipment_uuid", length = 36, nullable = false)
    private UUID shipmentUuid;

    @Column(name = "status_code", length = 40, nullable = false)
    private String statusCode;

    @Column(name = "description", length = 255, nullable = false)
    private String description;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;
}
