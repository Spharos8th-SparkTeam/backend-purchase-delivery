package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TradeStatusLogRepository extends JpaRepository<TradeStatusLog, Long> {

    List<TradeStatusLog> findByTradeUuidOrderByOccurredAtAsc(UUID tradeUuid);
}
