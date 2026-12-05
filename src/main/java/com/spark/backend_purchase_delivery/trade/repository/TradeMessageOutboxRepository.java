package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TradeMessageOutboxRepository extends JpaRepository<TradeMessageOutbox, Long> {

    Optional<TradeMessageOutbox> findByTradeUuid(UUID tradeUuid);

    List<TradeMessageOutbox> findByStatus(OutboxStatus status);
}
