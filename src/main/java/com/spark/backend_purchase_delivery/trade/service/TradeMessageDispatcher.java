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
    public void onTradeRequested(TradeRequested event) {
        tradeMessageSender.send(event.tradeId());
    }

    @Scheduled(fixedDelayString = "${clients.outbox-delay-ms:60000}")
    public void dispatchPending() {
        tradeMessageSender.sendPending();
    }
}
