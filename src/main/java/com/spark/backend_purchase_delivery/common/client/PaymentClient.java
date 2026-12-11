package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public interface PaymentClient {

    void cancelPayment(UUID paymentUuid, UUID buyerId);
}
