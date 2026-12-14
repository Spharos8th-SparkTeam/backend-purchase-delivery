package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentBindRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradePaymentApplyResponse;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServiceBindPaymentTest {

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
    private final UUID paymentId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private final UUID nextPaymentId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Test
    void bindsPaymentUuidWhileAwaitingPayment() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(paymentId);

        TradePaymentApplyResponse response = tradeService.bindPayment(tradeId, buyerId, request);

        assertThat(response.isApplied()).isTrue();
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
    }

    @Test
    void rejectsBindWhenBuyerAddressMissing() throws Exception {
        Trade trade = tradeWithoutBuyerAddress(TradePhase.AWAITING_PAYMENT);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(paymentId);

        assertThatThrownBy(() -> tradeService.bindPayment(tradeId, buyerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_BUYER_ADDRESS_REQUIRED);
        assertThat(trade.getPaymentUuid()).isNull();
    }

    @Test
    void rejectsBindWhenNotAwaitingPayment() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId))
                .thenReturn(Optional.of(trade(TradePhase.PAID)));
        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(paymentId);

        assertThatThrownBy(() -> tradeService.bindPayment(tradeId, buyerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
    }

    @Test
    void allowsIdempotentBindWithSamePaymentUuid() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(paymentId);

        TradePaymentApplyResponse response = tradeService.bindPayment(tradeId, buyerId, request);

        assertThat(response.isApplied()).isTrue();
        assertThat(response.getMessage()).isEqualTo("이미 연결된 결제 요청입니다");
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
        verify(paymentClient, never()).isRebindable(paymentId, buyerId);
    }

    @Test
    void rejectsBindWithDifferentPaymentUuidWithoutPrevious() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(nextPaymentId);

        assertThatThrownBy(() -> tradeService.bindPayment(tradeId, buyerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
    }

    @Test
    void rejectsStaleBindWhenPreviousDoesNotMatchCurrent() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        set(trade, "paymentStatus", TradePaymentStatus.FAILED);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(nextPaymentId);
        request.setPreviousPaymentUuid(UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd"));

        assertThatThrownBy(() -> tradeService.bindPayment(tradeId, buyerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
    }

    @Test
    void replacesPaymentUuidWhenPreviousMatchesAndLocallyFailed() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        set(trade, "paymentStatus", TradePaymentStatus.FAILED);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(nextPaymentId);
        request.setPreviousPaymentUuid(paymentId);

        TradePaymentApplyResponse response = tradeService.bindPayment(tradeId, buyerId, request);

        assertThat(response.isApplied()).isTrue();
        assertThat(trade.getPaymentUuid()).isEqualTo(nextPaymentId);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.PENDING);
        verify(paymentClient, never()).isRebindable(paymentId, buyerId);
    }

    @Test
    void replacesPaymentUuidWhenPaymentServiceAllowsRebind() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(paymentClient.isRebindable(paymentId, buyerId)).thenReturn(true);
        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(nextPaymentId);
        request.setPreviousPaymentUuid(paymentId);

        TradePaymentApplyResponse response = tradeService.bindPayment(tradeId, buyerId, request);

        assertThat(response.isApplied()).isTrue();
        assertThat(trade.getPaymentUuid()).isEqualTo(nextPaymentId);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.PENDING);
    }

    @Test
    void rejectsReplaceWhenPaymentStillActive() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", paymentId);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(paymentClient.isRebindable(paymentId, buyerId)).thenReturn(false);
        TradePaymentBindRequest request = new TradePaymentBindRequest();
        request.setPaymentUuid(nextPaymentId);
        request.setPreviousPaymentUuid(paymentId);

        assertThatThrownBy(() -> tradeService.bindPayment(tradeId, buyerId, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
    }

    private Trade trade(TradePhase phase) throws Exception {
        Trade trade = tradeWithoutBuyerAddress(phase);
        set(trade, "buyerRecipientName", "구매자");
        set(trade, "buyerPhoneNumber", "01012345678");
        set(trade, "buyerAddressLine", "서울 강남구 테헤란로 1");
        set(trade, "buyerCity", "서울");
        set(trade, "buyerAdminArea", "강남구");
        set(trade, "buyerCountry", "KR");
        set(trade, "buyerPostcode", "06236");
        return trade;
    }

    private Trade tradeWithoutBuyerAddress(TradePhase phase) throws Exception {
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
