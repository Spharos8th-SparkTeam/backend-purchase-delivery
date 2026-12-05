package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeMessageDispatcherTest {

    @Mock
    private TradeMessageOutboxRepository tradeMessageOutboxRepository;

    @Mock
    private ChatClient chatClient;

    @InjectMocks
    private TradeMessageSender tradeMessageSender;

    private final UUID tradeId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private final UUID chatRoomId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Test
    void sendsPendingMessageAfterCommit() {
        TradeMessageOutbox outbox = TradeMessageOutbox.pending(tradeId, chatRoomId, "신청");
        when(tradeMessageOutboxRepository.findByTradeUuid(tradeId)).thenReturn(Optional.of(outbox));

        tradeMessageSender.send(tradeId);

        verify(chatClient).notifyPurchaseRequest(chatRoomId, tradeId, "신청");
        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.SENT);
    }

    @Test
    void keepsPendingWhenChatSendFails() {
        TradeMessageOutbox outbox = TradeMessageOutbox.pending(tradeId, chatRoomId, "신청");
        when(tradeMessageOutboxRepository.findByTradeUuid(tradeId)).thenReturn(Optional.of(outbox));
        doThrow(new BusinessException(ErrorCode.UPSTREAM_FAILED))
                .when(chatClient)
                .notifyPurchaseRequest(chatRoomId, tradeId, "신청");

        tradeMessageSender.send(tradeId);

        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.PENDING);
    }
}
