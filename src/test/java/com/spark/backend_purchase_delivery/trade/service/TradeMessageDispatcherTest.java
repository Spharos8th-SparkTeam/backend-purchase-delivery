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

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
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
    void sendsPendingMessageAfterCommit() throws Exception {
        TradeMessageOutbox outbox = outbox(TradeMessageCode.PURCHASE_REQUEST, "신청", 1L);
        when(tradeMessageOutboxRepository.findForUpdate(tradeId, TradeMessageCode.PURCHASE_REQUEST))
                .thenReturn(Optional.of(outbox));
        when(tradeMessageOutboxRepository.existsByTradeUuidAndIdLessThanAndStatusNot(
                tradeId, 1L, OutboxStatus.SENT)).thenReturn(false);

        tradeMessageSender.send(tradeId, TradeMessageCode.PURCHASE_REQUEST);

        verify(chatClient).notifySystemMessage(chatRoomId, tradeId, "PURCHASE_REQUEST", "신청", actorId);
        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.SENT);
    }

    @Test
    void keepsPendingWhenChatSendFails() throws Exception {
        TradeMessageOutbox outbox = outbox(TradeMessageCode.PURCHASE_REQUEST, "신청", 1L);
        when(tradeMessageOutboxRepository.findForUpdate(tradeId, TradeMessageCode.PURCHASE_REQUEST))
                .thenReturn(Optional.of(outbox));
        when(tradeMessageOutboxRepository.existsByTradeUuidAndIdLessThanAndStatusNot(
                tradeId, 1L, OutboxStatus.SENT)).thenReturn(false);
        doThrow(new BusinessException(ErrorCode.UPSTREAM_FAILED))
                .when(chatClient)
                .notifySystemMessage(chatRoomId, tradeId, "PURCHASE_REQUEST", "신청", actorId);

        tradeMessageSender.send(tradeId, TradeMessageCode.PURCHASE_REQUEST);

        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.PENDING);
    }

    @Test
    void defersLaterMessageUntilPredecessorIsSent() throws Exception {
        TradeMessageOutbox payment = outbox(TradeMessageCode.PAYMENT_REQUEST, "수락", 2L);
        when(tradeMessageOutboxRepository.findForUpdate(tradeId, TradeMessageCode.PAYMENT_REQUEST))
                .thenReturn(Optional.of(payment));
        when(tradeMessageOutboxRepository.existsByTradeUuidAndIdLessThanAndStatusNot(
                tradeId, 2L, OutboxStatus.SENT)).thenReturn(true);

        tradeMessageSender.send(tradeId, TradeMessageCode.PAYMENT_REQUEST);

        assertThat(payment.getStatus()).isEqualTo(OutboxStatus.PENDING);
        verify(chatClient, never()).notifySystemMessage(any(), any(), any(), any(), any());
        verify(tradeMessageOutboxRepository, never()).save(any());
    }

    private TradeMessageOutbox outbox(TradeMessageCode code, String content, long id) throws Exception {
        TradeMessageOutbox outbox = TradeMessageOutbox.pending(tradeId, chatRoomId, code, content, actorId);
        Field field = TradeMessageOutbox.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(outbox, id);
        return outbox;
    }
}
