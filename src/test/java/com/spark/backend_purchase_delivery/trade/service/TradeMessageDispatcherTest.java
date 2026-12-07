package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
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
    private final UUID actorId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Test
    void sendsPendingMessageAfterCommit() {
        TradeMessageOutbox outbox = TradeMessageOutbox.pending(
                tradeId, chatRoomId, TradeMessageCode.PURCHASE_REQUEST, "신청", actorId);
        when(tradeMessageOutboxRepository.findForUpdate(tradeId, TradeMessageCode.PURCHASE_REQUEST))
                .thenReturn(Optional.of(outbox));

        tradeMessageSender.send(tradeId, TradeMessageCode.PURCHASE_REQUEST);

        verify(chatClient).notifySystemMessage(chatRoomId, tradeId, "PURCHASE_REQUEST", "신청", actorId);
        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.SENT);
    }

    @Test
    void keepsPendingWhenChatSendFails() {
        TradeMessageOutbox outbox = TradeMessageOutbox.pending(
                tradeId, chatRoomId, TradeMessageCode.PURCHASE_REQUEST, "신청", actorId);
        when(tradeMessageOutboxRepository.findForUpdate(tradeId, TradeMessageCode.PURCHASE_REQUEST))
                .thenReturn(Optional.of(outbox));
        doThrow(new BusinessException(ErrorCode.UPSTREAM_FAILED))
                .when(chatClient)
                .notifySystemMessage(chatRoomId, tradeId, "PURCHASE_REQUEST", "신청", actorId);

        tradeMessageSender.send(tradeId, TradeMessageCode.PURCHASE_REQUEST);

        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.PENDING);
    }
}
