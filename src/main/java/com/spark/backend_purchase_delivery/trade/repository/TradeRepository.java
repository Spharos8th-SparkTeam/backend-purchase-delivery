package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    Optional<Trade> findByTradeUuid(UUID tradeUuid);

    List<Trade> findByBuyerUuidAndPhaseInAndPaidAtIsNotNullOrderByCreatedAtDesc(
            UUID buyerUuid,
            Collection<TradePhase> phases
    );

    List<Trade> findBySellerUuidAndPhaseInAndPaidAtIsNotNullOrderByCreatedAtDesc(
            UUID sellerUuid,
            Collection<TradePhase> phases
    );
}
