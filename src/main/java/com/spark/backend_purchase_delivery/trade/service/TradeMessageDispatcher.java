package com.spark.backend_purchase_delivery.trade.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class TradeMessageDispatcher {

    private final TradeMessageSender tradeMessageSender;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQueuedTradeMessage(QueuedTradeMessage event) {
        tradeMessageSender.send(event.tradeId(), event.systemCode());
    }

    @Scheduled(fixedDelayString = "${clients.outbox-delay-ms:60000}")
    public void dispatchPending() {
        tradeMessageSender.findPending().forEach(outbox ->
                tradeMessageSender.send(outbox.getTradeUuid(), outbox.getSystemCode()));
    }
}
