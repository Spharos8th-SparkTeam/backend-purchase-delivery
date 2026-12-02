package com.spark.backend_purchase_delivery.trade.dto.response;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CancelReasonResponse {

    private String reasonCode;
    private String label;
    private int sortOrder;
}
