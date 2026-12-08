package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class TradeMessageSender {

    private final TradeMessageOutboxRepository tradeMessageOutboxRepository;
    private final ChatClient chatClient;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void send(UUID tradeId, TradeMessageCode systemCode) {
        TradeMessageOutbox outbox = tradeMessageOutboxRepository
                .findForUpdate(tradeId, systemCode)
                .orElse(null);
        if (outbox == null || outbox.getStatus() == OutboxStatus.SENT) {
            return;
        }
        if (hasUnsentPredecessor(outbox)) {
            log.debug("선행 거래 메시지가 남아 발송을 보류. tradeId={} systemCode={}", tradeId, systemCode);
            return;
        }
        try {
            chatClient.notifySystemMessage(
                    outbox.getChatRoomUuid(),
                    outbox.getTradeUuid(),
                    outbox.getSystemCode().name(),
                    outbox.getContent(),
                    outbox.getActorMemberUuid()
            );
            outbox.markSent();
            tradeMessageOutboxRepository.save(outbox);
        } catch (RuntimeException exception) {
            log.warn("거래 메시지 발송을 다음 시도로 남김. tradeId={}", tradeId);
        }
    }

    private boolean hasUnsentPredecessor(TradeMessageOutbox outbox) {
        if (outbox.getId() == null) {
            return false;
        }
        return tradeMessageOutboxRepository.existsByTradeUuidAndIdLessThanAndStatusNot(
                outbox.getTradeUuid(),
                outbox.getId(),
                OutboxStatus.SENT
        );
    }

    public List<TradeMessageOutbox> findPending() {
        return tradeMessageOutboxRepository.findByStatus(OutboxStatus.PENDING);
    }
}
