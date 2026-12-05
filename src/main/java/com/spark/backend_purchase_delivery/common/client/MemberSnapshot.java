package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public record MemberSnapshot(
        UUID userId,
        String nickname,
        String email
) {
}
