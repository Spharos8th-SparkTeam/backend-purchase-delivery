package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
class TradeMessageSendTransactionTest {

    @Autowired
    private TradeMessageSender tradeMessageSender;

    @Autowired
    private TradeMessageDispatcher tradeMessageDispatcher;

    @Autowired
    private TradeMessageOutboxRepository tradeMessageOutboxRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private ChatClient chatClient;

    @AfterEach
    void deleteRows() {
        tradeMessageOutboxRepository.deleteAll();
    }

    @Test
    void sentStatusIsVisibleAfterTheSendTransaction() {
        UUID tradeId = UUID.fromString("12121212-1212-1212-1212-121212121212");
        UUID chatRoomId = UUID.fromString("34343434-3434-3434-3434-343434343434");
        UUID actorId = UUID.fromString("56565656-5656-5656-5656-565656565656");
        tradeMessageOutboxRepository.save(TradeMessageOutbox.pending(
                tradeId,
                chatRoomId,
                TradeMessageCode.PURCHASE_REQUEST,
                "신청",
                actorId
        ));

        tradeMessageSender.send(tradeId, TradeMessageCode.PURCHASE_REQUEST);

        OutboxStatus status = readStatus(tradeId, TradeMessageCode.PURCHASE_REQUEST);
        assertThat(status).isEqualTo(OutboxStatus.SENT);
        verify(chatClient).notifySystemMessage(
                chatRoomId, tradeId, "PURCHASE_REQUEST", "신청", actorId);
    }

    @Test
    void schedulerSendsPendingRowOnce() {
        UUID tradeId = UUID.fromString("78787878-7878-7878-7878-787878787878");
        UUID chatRoomId = UUID.fromString("90909090-9090-9090-9090-909090909090");
        UUID actorId = UUID.fromString("abababab-abab-abab-abab-abababababab");
        tradeMessageOutboxRepository.save(TradeMessageOutbox.pending(
                tradeId,
                chatRoomId,
                TradeMessageCode.PAYMENT_REQUEST,
                "수락",
                actorId
        ));

        tradeMessageDispatcher.dispatchPending();
        tradeMessageDispatcher.dispatchPending();

        assertThat(readStatus(tradeId, TradeMessageCode.PAYMENT_REQUEST)).isEqualTo(OutboxStatus.SENT);
        verify(chatClient, times(1)).notifySystemMessage(
                chatRoomId, tradeId, "PAYMENT_REQUEST", "수락", actorId);
    }

    private OutboxStatus readStatus(UUID tradeId, TradeMessageCode systemCode) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
        return template.execute(status -> tradeMessageOutboxRepository
                .findByTradeUuidAndSystemCode(tradeId, systemCode)
                .orElseThrow()
                .getStatus());
    }
}
