package com.spark.backend_purchase_delivery.trade.dto.kafka;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentEventData {

    private UUID paymentUuid;
    private UUID refundUuid;
    private UUID tradeUuid;
    private UUID buyerUuid;
    private UUID productUuid;
    private BigDecimal amount;
    private BigDecimal refundAmount;
    private String currencyCode;
    private String methodCode;
    private String status;
    private String approvedAt;
    private String refundedAt;
}
