package com.spark.backend_purchase_delivery.shipment.entity;

import com.spark.backend_purchase_delivery.common.entity.BaseEntity;
import com.spark.backend_purchase_delivery.shipment.enums.ShipmentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "shipment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shipment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "shipment_uuid", length = 36, nullable = false, unique = true)
    private UUID shipmentUuid;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "trade_uuid", length = 36, nullable = false, unique = true)
    private UUID tradeUuid;

    @Column(name = "courier_name", length = 50, nullable = false)
    private String courierName;

    @Column(name = "tracking_number", length = 64, nullable = false)
    private String trackingNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private ShipmentStatus status;

    @Column(name = "shipped_at")
    private LocalDateTime shippedAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    public static Shipment register(
            UUID tradeId,
            String courierName,
            String trackingNumber,
            LocalDateTime shippedAt
    ) {
        Shipment shipment = new Shipment();
        shipment.shipmentUuid = UUID.randomUUID();
        shipment.tradeUuid = tradeId;
        shipment.courierName = courierName;
        shipment.trackingNumber = trackingNumber;
        shipment.status = ShipmentStatus.SHIPPED;
        shipment.shippedAt = shippedAt;
        return shipment;
    }

    public void markDelivered(LocalDateTime deliveredAt) {
        this.status = ShipmentStatus.DELIVERED;
        this.deliveredAt = deliveredAt;
    }
}
