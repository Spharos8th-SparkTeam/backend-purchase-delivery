package com.spark.backend_purchase_delivery.trade.entity;

import com.spark.backend_purchase_delivery.common.entity.BaseEntity;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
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

import java.util.UUID;

@Getter
@Entity
@Table(name = "trade_message_outbox")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TradeMessageOutbox extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "trade_uuid", length = 36, nullable = false, unique = true)
    private UUID tradeUuid;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "chat_room_uuid", length = 36, nullable = false)
    private UUID chatRoomUuid;

    @Column(name = "content", length = 500, nullable = false)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private OutboxStatus status;

    public static TradeMessageOutbox pending(UUID tradeId, UUID chatRoomId, String content) {
        TradeMessageOutbox outbox = new TradeMessageOutbox();
        outbox.tradeUuid = tradeId;
        outbox.chatRoomUuid = chatRoomId;
        outbox.content = content;
        outbox.status = OutboxStatus.PENDING;
        return outbox;
    }

    public void markSent() {
        this.status = OutboxStatus.SENT;
    }
}
