package com.spark.backend_purchase_delivery.trade.entity;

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
@Table(name = "payment_anomaly")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentAnomaly {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "event_id", length = 36, nullable = false)
    private UUID eventId;

    @Column(name = "event_type", length = 80, nullable = false)
    private String eventType;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "trade_uuid", length = 36)
    private UUID tradeUuid;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "payment_uuid", length = 36)
    private UUID paymentUuid;

    @Column(name = "reason", length = 80, nullable = false)
    private String reason;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    public static PaymentAnomaly of(
            UUID eventId,
            String eventType,
            UUID tradeUuid,
            UUID paymentUuid,
            String reason,
            String detail,
            LocalDateTime createdAt
    ) {
        PaymentAnomaly anomaly = new PaymentAnomaly();
        anomaly.eventId = eventId;
        anomaly.eventType = eventType;
        anomaly.tradeUuid = tradeUuid;
        anomaly.paymentUuid = paymentUuid;
        anomaly.reason = reason;
        anomaly.detail = detail;
        anomaly.createdAt = createdAt;
        return anomaly;
    }
}
