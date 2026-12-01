package com.spark.backend_purchase_delivery.trade.dto.response;

import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Builder
public class TradeStatusLogResponse {

    private TradePhase fromPhase;
    private TradePhase toPhase;
    private UUID actorId;
    private String reasonText;
    private LocalDateTime occurredAt;
}
