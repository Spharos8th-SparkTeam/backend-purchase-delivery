package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentBindRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentSucceededRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradePaymentApplyResponse;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServicePaymentSyncTest {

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

    @Mock
    private TransactionTemplate transactionTemplate;

    @InjectMocks
    private TradeService tradeService;

    private final UUID tradeId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private final UUID buyerId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID sellerId = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private final UUID paymentUuid = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @BeforeEach
    void stubTransactionTemplate() {
        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(new SimpleTransactionStatus());
        });
    }

    @Test
    void bindsPaymentOnAwaitingPayment() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(paymentUuid);

        TradePaymentApplyResponse response = tradeService.bindPayment(tradeId, buyerId, request);

        assertThat(response.isApplied()).isTrue();
        assertThat(response.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentUuid);
        verify(paymentClient, never()).cancelPayment(any(), any());
    }

    @Test
    void expiresPreviousPaymentWhenRebinding() throws Exception {
        UUID previousPaymentUuid = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", previousPaymentUuid);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(paymentUuid);

        tradeService.bindPayment(tradeId, buyerId, request);

        verify(paymentClient).cancelPayment(previousPaymentUuid, buyerId);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentUuid);
    }

    @Test
    void marksPaidOnPaymentSucceeded() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentUuid);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        Instant paidInstant = Instant.parse("2026-03-11T03:00:00Z");
        TradePaymentSucceededRequest request = new TradePaymentSucceededRequest();
        request.setPaymentUuid(paymentUuid);
        request.setPaidAt(paidInstant);

        TradePaymentApplyResponse response = tradeService.applyPaymentSucceeded(tradeId, buyerId, request);

        assertThat(response.isApplied()).isTrue();
        assertThat(response.getPhase()).isEqualTo(TradePhase.PAID);
        assertThat(trade.getPhase()).isEqualTo(TradePhase.PAID);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.PAID);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentUuid);
        assertThat(trade.getPaidAt()).isEqualTo(LocalDateTime.ofInstant(paidInstant, ZoneId.systemDefault()));
        ArgumentCaptor<TradeStatusLog> captor = ArgumentCaptor.forClass(TradeStatusLog.class);
        verify(tradeStatusLogRepository).save(captor.capture());
        assertThat(captor.getValue().getToPhase()).isEqualTo(TradePhase.PAID);
        assertThat(captor.getValue().getReasonText()).isEqualTo("결제 완료");
    }

    @Test
    void skipsPaidWhenTradeAlreadyCanceled() throws Exception {
        Trade trade = trade(TradePhase.CANCELED);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        TradePaymentSucceededRequest request = new TradePaymentSucceededRequest();
        request.setPaymentUuid(paymentUuid);
        request.setPaidAt(Instant.parse("2026-03-11T03:00:00Z"));

        TradePaymentApplyResponse response = tradeService.applyPaymentSucceeded(tradeId, buyerId, request);

        assertThat(response.isApplied()).isFalse();
        assertThat(response.getPhase()).isEqualTo(TradePhase.CANCELED);
        assertThat(trade.getPhase()).isEqualTo(TradePhase.CANCELED);
        assertThat(trade.getPaidAt()).isNull();
    }

    @Test
    void rejectsSucceededWithoutBoundPayment() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        TradePaymentSucceededRequest request = new TradePaymentSucceededRequest();
        request.setPaymentUuid(paymentUuid);
        request.setPaidAt(Instant.parse("2026-03-11T03:00:00Z"));

        assertThatThrownBy(() -> tradeService.applyPaymentSucceeded(tradeId, buyerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
    }

    @Test
    void rejectsSucceededWhenPaymentUuidMismatches() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"));
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        TradePaymentSucceededRequest request = new TradePaymentSucceededRequest();
        request.setPaymentUuid(paymentUuid);
        request.setPaidAt(Instant.parse("2026-03-11T03:00:00Z"));

        assertThatThrownBy(() -> tradeService.applyPaymentSucceeded(tradeId, buyerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
    }

    @Test
    void rejectsBindWhenNotAwaitingPayment() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.REQUESTED)));

        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(paymentUuid);

        assertThatThrownBy(() -> tradeService.bindPayment(tradeId, buyerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
    }

    @Test
    void rejectsSucceededWhenSellerCalls() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentUuid);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        TradePaymentSucceededRequest request = new TradePaymentSucceededRequest();
        request.setPaymentUuid(paymentUuid);
        request.setPaidAt(Instant.parse("2026-03-11T03:00:00Z"));

        assertThatThrownBy(() -> tradeService.applyPaymentSucceeded(tradeId, sellerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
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
