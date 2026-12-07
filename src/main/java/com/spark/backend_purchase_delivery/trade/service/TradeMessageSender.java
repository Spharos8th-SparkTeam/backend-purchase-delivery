package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class TradeMessageSender {

    private final TradeMessageOutboxRepository tradeMessageOutboxRepository;
    private final ChatClient chatClient;

    @Transactional
    public void send(UUID tradeId, TradeMessageCode systemCode) {
        TradeMessageOutbox outbox = tradeMessageOutboxRepository
                .findByTradeUuidAndSystemCode(tradeId, systemCode)
                .orElse(null);
        if (outbox == null || outbox.getStatus() == OutboxStatus.SENT) {
            return;
        }
        try {
            chatClient.notifySystemMessage(
                    outbox.getChatRoomUuid(),
                    outbox.getTradeUuid(),
                    outbox.getSystemCode().name(),
                    outbox.getContent()
            );
            outbox.markSent();
            tradeMessageOutboxRepository.save(outbox);
        } catch (RuntimeException exception) {
            log.warn("거래 메시지 발송을 다음 시도로 남김. tradeId={}", tradeId);
        }
    }

    @Transactional
    public void sendPending() {
        tradeMessageOutboxRepository.findByStatus(OutboxStatus.PENDING)
                .forEach(outbox -> send(outbox.getTradeUuid(), outbox.getSystemCode()));
    }
}
