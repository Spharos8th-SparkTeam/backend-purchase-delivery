package com.spark.backend_purchase_delivery.trade.dto.response;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class TradeCountResponse {

    private long purchaseCount;
    private long saleCount;
}
