package com.spark.backend_purchase_delivery.trade.dto.kafka;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentEventMessage {

    private UUID eventId;
    private String eventType;
    private Integer eventVersion;
    private String occurredAt;
    private PaymentEventData data;
}
