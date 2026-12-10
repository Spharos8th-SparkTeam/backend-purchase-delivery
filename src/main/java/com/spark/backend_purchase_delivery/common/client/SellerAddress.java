package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public record SellerAddress(
        UUID addressId,
        String recipientName,
        String addressLine,
        String addressDetail,
        String postcode
) {
}
