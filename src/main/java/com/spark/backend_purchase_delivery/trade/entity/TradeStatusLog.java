package com.spark.backend_purchase_delivery.trade.entity;

import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Entity
@Table(name = "trade_status_log")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TradeStatusLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_phase", length = 32)
    private TradePhase fromPhase;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_phase", length = 32, nullable = false)
    private TradePhase toPhase;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "actor_uuid", length = 36)
    private UUID actorUuid;

    @Column(name = "reason_text", length = 200)
    private String reasonText;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "trade_uuid", length = 36, nullable = false)
    private UUID tradeUuid;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    public static TradeStatusLog record(
            TradePhase fromPhase,
            TradePhase toPhase,
            UUID actorUuid,
            String reasonText,
            UUID tradeUuid,
            LocalDateTime occurredAt
    ) {
        TradeStatusLog log = new TradeStatusLog();
        log.fromPhase = fromPhase;
        log.toPhase = toPhase;
        log.actorUuid = actorUuid;
        log.reasonText = reasonText;
        log.tradeUuid = tradeUuid;
        log.occurredAt = occurredAt;
        return log;
    }
}
