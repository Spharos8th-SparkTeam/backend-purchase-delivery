package com.spark.backend_purchase_delivery.trade.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class TradePaymentBindRequest {

    @NotNull
    private UUID paymentUuid;
}
