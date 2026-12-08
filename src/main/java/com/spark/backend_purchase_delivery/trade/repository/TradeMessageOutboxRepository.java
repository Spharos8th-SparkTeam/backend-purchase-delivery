package com.spark.backend_purchase_delivery.trade.repository;

import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TradeMessageOutboxRepository extends JpaRepository<TradeMessageOutbox, Long> {

    Optional<TradeMessageOutbox> findByTradeUuidAndSystemCode(UUID tradeUuid, TradeMessageCode systemCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select outbox from TradeMessageOutbox outbox
            where outbox.tradeUuid = :tradeUuid and outbox.systemCode = :systemCode
            """)
    Optional<TradeMessageOutbox> findForUpdate(
            @Param("tradeUuid") UUID tradeUuid,
            @Param("systemCode") TradeMessageCode systemCode
    );

    List<TradeMessageOutbox> findByStatus(OutboxStatus status);

    boolean existsByTradeUuidAndIdLessThanAndStatusNot(
            UUID tradeUuid,
            Long id,
            OutboxStatus status
    );
}
