package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeCancelRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.entity.CancelReason;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServiceCancelTest {

    @Mock
    private TradeRepository tradeRepository;

    @Mock
    private TradeStatusLogRepository tradeStatusLogRepository;

    @Mock
    private CancelReasonRepository cancelReasonRepository;

    @Mock
    private ShipmentRepository shipmentRepository;

    @Mock
    private ProductClient productClient;

    @Mock
    private UserClient userClient;

    @Mock
    private ChatClient chatClient;

    @Mock
    private PaymentClient paymentClient;

    @Mock
    private TradeMessageOutboxRepository tradeMessageOutboxRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TradeService tradeService;

    private final UUID tradeId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private final UUID buyerId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID sellerId = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private final UUID otherId = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private final UUID paymentId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Test
    void cancelsBeforePayment() throws Exception {
        Trade trade = trade(TradePhase.REQUESTED);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.of(reason()));

        TradeActionResponse response = tradeService.cancelTrade(tradeId, buyerId, request());

        assertThat(response.getPhase()).isEqualTo(TradePhase.CANCELED);
        assertThat(response.getMessage()).isEqualTo("거래가 취소되었습니다");
        assertThat(trade.getCancelReasonCode()).isEqualTo("CHANGED_MIND");
        assertThat(trade.getCanceledAt()).isNotNull();
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.CANCELED);
        assertThat(savedLog().getToPhase()).isEqualTo(TradePhase.CANCELED);
        verify(paymentClient, never()).cancelPayment(any(), any());
    }

    @Test
    void cancelsAwaitingPaymentAndExpiresSessionWhenPaymentUuidPresent() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.of(reason()));

        TradeActionResponse response = tradeService.cancelTrade(tradeId, buyerId, request());

        assertThat(response.getPhase()).isEqualTo(TradePhase.CANCELED);
        verify(paymentClient).cancelPayment(paymentId, buyerId);
    }

    @Test
    void cancelsAwaitingPaymentWithoutPaymentUuidWithoutCallingPayment() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.of(reason()));

        tradeService.cancelTrade(tradeId, buyerId, request());

        verify(paymentClient, never()).cancelPayment(any(), any());
        assertThat(trade.getPhase()).isEqualTo(TradePhase.CANCELED);
    }

    @Test
    void keepsAwaitingPaymentWhenPaymentCancelFails() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.of(reason()));
        doThrow(new BusinessException(ErrorCode.TRADE_PAYMENT_ALREADY_COMPLETED))
                .when(paymentClient)
                .cancelPayment(paymentId, buyerId);

        assertThatThrownBy(() -> tradeService.cancelTrade(tradeId, buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_PAYMENT_ALREADY_COMPLETED);

        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
        verify(tradeStatusLogRepository, never()).save(any());
    }

    @Test
    void keepsAwaitingPaymentWhenPaymentCancelTimesOut() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.of(reason()));
        doThrow(new BusinessException(ErrorCode.UPSTREAM_FAILED))
                .when(paymentClient)
                .cancelPayment(paymentId, buyerId);

        assertThatThrownBy(() -> tradeService.cancelTrade(tradeId, buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UPSTREAM_FAILED);

        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
        verify(tradeStatusLogRepository, never()).save(any());
    }

    @Test
    void requestsCancelAfterDelivery() throws Exception {
        Trade trade = trade(TradePhase.DELIVERED);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.of(reason()));

        TradeActionResponse response = tradeService.cancelTrade(tradeId, sellerId, request());

        assertThat(response.getPhase()).isEqualTo(TradePhase.CANCEL_REQUESTED);
        assertThat(response.getMessage()).isEqualTo("취소 요청이 접수되었습니다");
        assertThat(trade.getCancelRequestedAt()).isNotNull();
        assertThat(trade.getCanceledAt()).isNull();
        assertThat(savedLog().getToPhase()).isEqualTo(TradePhase.CANCEL_REQUESTED);
    }

    @Test
    void requestsCancelAfterPayment() throws Exception {
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.of(reason()));
        for (TradePhase phase : new TradePhase[] {TradePhase.PAID, TradePhase.SHIPPING}) {
            Trade trade = trade(phase);
            when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

            TradeActionResponse response = tradeService.cancelTrade(tradeId, buyerId, request());

            assertThat(response.getPhase()).isEqualTo(TradePhase.CANCEL_REQUESTED);
            assertThat(trade.getCanceledAt()).isNull();
        }
    }

    @Test
    void rejectsConfirmedCancel() throws Exception {
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.of(reason()));
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.CONFIRMED)));

        assertThatThrownBy(() -> tradeService.cancelTrade(tradeId, buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_CANCELABLE);
        verify(tradeStatusLogRepository, never()).save(any());
    }

    @Test
    void rejectsNonParticipant() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.REQUESTED)));

        assertThatThrownBy(() -> tradeService.cancelTrade(tradeId, otherId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
        verify(cancelReasonRepository, never()).findByReasonCode(any());
    }

    @Test
    void rejectsUnknownReason() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.REQUESTED)));
        when(cancelReasonRepository.findByReasonCode("changed_mind")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tradeService.cancelTrade(tradeId, buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CANCEL_REASON_NOT_FOUND);
    }

    private CancelReason reason() throws Exception {
        Constructor<CancelReason> constructor = CancelReason.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        CancelReason reason = constructor.newInstance();
        Field field = CancelReason.class.getDeclaredField("reasonCode");
        field.setAccessible(true);
        field.set(reason, "CHANGED_MIND");
        return reason;
    }

    private TradeCancelRequest request() {
        TradeCancelRequest request = new TradeCancelRequest();
        request.setCancelReasonCode("changed_mind");
        request.setCancelDetail("단순 변심");
        return request;
    }

    private TradeStatusLog savedLog() {
        ArgumentCaptor<TradeStatusLog> captor = ArgumentCaptor.forClass(TradeStatusLog.class);
        verify(tradeStatusLogRepository).save(captor.capture());
        return captor.getValue();
    }

    private Trade trade(TradePhase phase) throws Exception {
        Constructor<Trade> constructor = Trade.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Trade trade = constructor.newInstance();
        set(trade, "tradeUuid", tradeId);
        set(trade, "buyerUuid", buyerId);
        set(trade, "sellerUuid", sellerId);
        set(trade, "phase", phase);
        set(trade, "paymentStatus", TradePaymentStatus.PENDING);
        return trade;
    }

    private void set(Trade trade, String name, Object value) throws Exception {
        Field field = Trade.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(trade, value);
    }
}
