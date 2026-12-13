package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public interface PaymentClient {

    void cancelPayment(UUID paymentUuid, UUID buyerId);

    // FAILED / CANCELED 이면 재결제 바인딩 허용
    boolean isRebindable(UUID paymentUuid, UUID buyerId);
}
