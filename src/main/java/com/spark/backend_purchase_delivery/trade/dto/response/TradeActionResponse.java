package com.spark.backend_purchase_delivery.trade.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Builder
public class TradeActionResponse {

    private UUID tradeId;
    private TradePhase phase;
    private String message;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal productPriceAmount;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal feeRatePercent;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal feeAmount;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal netAmount;
}
