package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public interface UserClient {

    MemberSnapshot getUser(UUID userId);

    MemberSnapshot getMemberSnapshot(UUID userId);

    SellerAddress getSellerAddress(UUID sellerId, UUID addressId);
}
