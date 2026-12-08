package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public interface ProductClient {

    ProductSnapshot getProduct(UUID productId);
}
