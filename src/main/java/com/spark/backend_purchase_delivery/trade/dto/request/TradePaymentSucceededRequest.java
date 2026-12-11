package com.spark.backend_purchase_delivery.trade.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
public class TradePaymentSucceededRequest {

    @NotNull
    private UUID paymentUuid;

    @NotNull
    private Instant paidAt;
}
