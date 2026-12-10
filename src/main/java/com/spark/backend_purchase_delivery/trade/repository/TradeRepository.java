package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    Optional<Trade> findByTradeUuid(UUID tradeUuid);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trade t where t.tradeUuid = :tradeUuid")
    Optional<Trade> findByTradeUuidForUpdate(@Param("tradeUuid") UUID tradeUuid);

    List<Trade> findByBuyerUuidAndPhaseInAndPaidAtIsNotNullOrderByCreatedAtDesc(
            UUID buyerUuid,
            Collection<TradePhase> phases
    );

    List<Trade> findBySellerUuidAndPhaseInAndPaidAtIsNotNullOrderByCreatedAtDesc(
            UUID sellerUuid,
            Collection<TradePhase> phases
    );

    long countByBuyerUuidAndPhaseInAndPaidAtIsNotNull(
            UUID buyerUuid,
            Collection<TradePhase> phases
    );

    long countBySellerUuidAndPhaseInAndPaidAtIsNotNull(
            UUID sellerUuid,
            Collection<TradePhase> phases
    );
}
