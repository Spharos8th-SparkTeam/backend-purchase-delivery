package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public record ChatRoomSnapshot(
        UUID chatRoomId,
        UUID productId,
        UUID sellerId,
        UUID buyerId
) {
}
