package com.spark.backend_purchase_delivery.trade.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Entity
@Table(name = "failed_payment_event")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FailedPaymentEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "topic", length = 120, nullable = false)
    private String topic;

    @Column(name = "partition_no", nullable = false)
    private int partitionNo;

    @Column(name = "record_offset", nullable = false)
    private long recordOffset;

    @Lob
    @Column(name = "payload", nullable = false)
    private String payload;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public static FailedPaymentEvent of(
            String topic,
            int partitionNo,
            long recordOffset,
            String payload,
            String errorMessage,
            LocalDateTime createdAt
    ) {
        FailedPaymentEvent event = new FailedPaymentEvent();
        event.topic = topic;
        event.partitionNo = partitionNo;
        event.recordOffset = recordOffset;
        event.payload = payload == null ? "" : payload;
        event.errorMessage = truncate(errorMessage, 500);
        event.createdAt = createdAt;
        return event;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
