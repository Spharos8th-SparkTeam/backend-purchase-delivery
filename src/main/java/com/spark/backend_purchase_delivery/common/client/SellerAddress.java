package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

// 회원 주소록 스냅샷. 구매자 배송지·판매자 발송지 공통이다.
public record SellerAddress(
        UUID addressId,
        String recipientName,
        String phoneNumber,
        String addressLine,
        String addressDetail,
        String city,
        String adminArea,
        String country,
        String postcode
) {
}
