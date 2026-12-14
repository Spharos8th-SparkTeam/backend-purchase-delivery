package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.SellerAddress;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeAcceptRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServiceDecisionTest {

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
    private final UUID chatRoomId = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private final UUID addressId = UUID.fromString("33333333-3333-4333-8333-333333333333");

    @Test
    void sellerAcceptMovesToAwaitingPaymentWithoutPaying() throws Exception {
        Trade trade = trade(TradePhase.REQUESTED);
        set(trade, "productPriceAmount", new BigDecimal("96.00"));
        set(trade, "feeRatePercent", new BigDecimal("10.00"));
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(tradeMessageOutboxRepository.findByTradeUuidAndSystemCode(tradeId, TradeMessageCode.PURCHASE_REQUEST))
                .thenReturn(Optional.of(purchaseRequest()));
        when(userClient.getSellerAddress(sellerId, addressId)).thenReturn(sellerAddress());

        TradeActionResponse response = tradeService.acceptTrade(tradeId, sellerId, acceptRequest());

        assertThat(response.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(response.getProductPriceAmount()).isEqualByComparingTo("96.00");
        assertThat(response.getFeeRatePercent()).isEqualByComparingTo("10.00");
        assertThat(response.getFeeAmount()).isEqualByComparingTo("9.60");
        assertThat(response.getNetAmount()).isEqualByComparingTo("86.40");
        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(trade.getAcceptedAt()).isNotNull();
        assertThat(trade.getSellerRecipientName()).isEqualTo("킴스파크");
        assertThat(trade.getSellerPhoneNumber()).isEqualTo("01098765432");
        assertThat(trade.getSellerAddressLine()).isEqualTo("서울 성동구 연무장길 18");
        assertThat(trade.getSellerAddressDetail()).isEqualTo("1층");
        assertThat(trade.getSellerCity()).isEqualTo("서울");
        assertThat(trade.getSellerAdminArea()).isEqualTo("성동구");
        assertThat(trade.getSellerCountry()).isEqualTo("KR");
        assertThat(trade.getSellerPostcode()).isEqualTo("04799");
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.PENDING);
        assertThat(trade.getPaidAt()).isNull();
        assertThat(trade.getPayoutAccountCipher()).isNull();
        ArgumentCaptor<TradeMessageOutbox> outbox = ArgumentCaptor.forClass(TradeMessageOutbox.class);
        verify(tradeMessageOutboxRepository).save(outbox.capture());
        assertThat(outbox.getValue().getSystemCode()).isEqualTo(TradeMessageCode.PAYMENT_REQUEST);
        assertThat(outbox.getValue().getChatRoomUuid()).isEqualTo(chatRoomId);
        assertThat(outbox.getValue().getStatus()).isEqualTo(OutboxStatus.PENDING);
        verify(eventPublisher).publishEvent(new QueuedTradeMessage(tradeId, TradeMessageCode.PAYMENT_REQUEST));
        verify(chatClient, never()).notifySystemMessage(any(), any(), any(), any(), any());
        verify(productClient, never()).getProduct(any());
    }

    @Test
    void buyerCannotAccept() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.REQUESTED)));

        assertThatThrownBy(() -> tradeService.acceptTrade(tradeId, buyerId, acceptRequest()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
        verify(tradeMessageOutboxRepository, never()).save(any());
    }

    @Test
    void paidTradeCannotBeAccepted() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.PAID)));

        assertThatThrownBy(() -> tradeService.acceptTrade(tradeId, sellerId, acceptRequest()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_ACCEPTABLE);
    }

    @Test
    void sellerRejectCancelsBeforePayment() throws Exception {
        Trade trade = trade(TradePhase.REQUESTED);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(tradeMessageOutboxRepository.findByTradeUuidAndSystemCode(tradeId, TradeMessageCode.PURCHASE_REQUEST))
                .thenReturn(Optional.of(purchaseRequest()));

        TradeActionResponse response = tradeService.rejectTrade(tradeId, sellerId);

        assertThat(response.getPhase()).isEqualTo(TradePhase.CANCELED);
        assertThat(trade.getPhase()).isEqualTo(TradePhase.CANCELED);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.CANCELED);
        assertThat(trade.getPaidAt()).isNull();
        ArgumentCaptor<TradeStatusLog> statusLog = ArgumentCaptor.forClass(TradeStatusLog.class);
        verify(tradeStatusLogRepository).save(statusLog.capture());
        assertThat(statusLog.getValue().getReasonText()).isEqualTo("구매 거절");
        ArgumentCaptor<TradeMessageOutbox> outbox = ArgumentCaptor.forClass(TradeMessageOutbox.class);
        verify(tradeMessageOutboxRepository).save(outbox.capture());
        assertThat(outbox.getValue().getSystemCode()).isEqualTo(TradeMessageCode.PURCHASE_REJECTED);
        verify(eventPublisher).publishEvent(new QueuedTradeMessage(tradeId, TradeMessageCode.PURCHASE_REJECTED));
        verify(chatClient, never()).notifySystemMessage(any(), any(), any(), any(), any());
        verify(productClient, never()).getProduct(any());
    }

    @Test
    void acceptedTradeCannotBeRejected() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId))
                .thenReturn(Optional.of(trade(TradePhase.AWAITING_PAYMENT)));

        assertThatThrownBy(() -> tradeService.rejectTrade(tradeId, sellerId))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_REJECTABLE);
        verify(tradeMessageOutboxRepository, never()).save(any());
    }

    @Test
    void unknownSellerAddressIsRejected() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.REQUESTED)));
        when(userClient.getSellerAddress(sellerId, addressId))
                .thenThrow(new BusinessException(ErrorCode.INVALID_REQUEST));

        assertThatThrownBy(() -> tradeService.acceptTrade(tradeId, sellerId, acceptRequest()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        verify(tradeMessageOutboxRepository, never()).save(any());
    }

    private TradeAcceptRequest acceptRequest() {
        TradeAcceptRequest request = new TradeAcceptRequest();
        request.setAddressId(addressId);
        return request;
    }

    private SellerAddress sellerAddress() {
        return new SellerAddress(
                addressId,
                "킴스파크",
                "01098765432",
                "서울 성동구 연무장길 18",
                "1층",
                "서울",
                "성동구",
                "KR",
                "04799"
        );
    }

    private TradeMessageOutbox purchaseRequest() {
        return TradeMessageOutbox.pending(
                tradeId, chatRoomId, TradeMessageCode.PURCHASE_REQUEST, "신청", buyerId);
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
