package com.spark.backend_purchase_delivery.trade.entity;

import com.spark.backend_purchase_delivery.common.entity.BaseEntity;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Getter
@Entity
@Table(
        name = "trade_message_outbox",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_trade_message_outbox_trade_code",
                columnNames = {"trade_uuid", "system_code"}
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TradeMessageOutbox extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "trade_uuid", length = 36, nullable = false)
    private UUID tradeUuid;

    @Enumerated(EnumType.STRING)
    @Column(name = "system_code", length = 40, nullable = false)
    private TradeMessageCode systemCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "chat_room_uuid", length = 36, nullable = false)
    private UUID chatRoomUuid;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "actor_member_uuid", length = 36, nullable = false)
    private UUID actorMemberUuid;

    @Column(name = "content", length = 500, nullable = false)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private OutboxStatus status;

    public static TradeMessageOutbox pending(
            UUID tradeId,
            UUID chatRoomId,
            TradeMessageCode systemCode,
            String content,
            UUID actorId
    ) {
        TradeMessageOutbox outbox = new TradeMessageOutbox();
        outbox.tradeUuid = tradeId;
        outbox.chatRoomUuid = chatRoomId;
        outbox.systemCode = systemCode;
        outbox.content = content;
        outbox.actorMemberUuid = actorId;
        outbox.status = OutboxStatus.PENDING;
        return outbox;
    }

    public void markSent() {
        this.status = OutboxStatus.SENT;
    }
}
