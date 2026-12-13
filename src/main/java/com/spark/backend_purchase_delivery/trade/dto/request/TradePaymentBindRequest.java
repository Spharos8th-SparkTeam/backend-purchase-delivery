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

    // 재결제 시 현재 거래에 연결된 UUID. 지연된 과거 바인딩이 새 UUID를 덮어쓰지 않게 비교한다.
    private UUID previousPaymentUuid;
}
