package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.SellerAddress;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeBuyerAddressRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServiceBuyerAddressTest {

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
    private final UUID addressId = UUID.fromString("33333333-3333-4333-8333-333333333333");

    @Test
    void savesBuyerAddressWhileAwaitingPayment() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(userClient.getSellerAddress(buyerId, addressId)).thenReturn(buyerAddress());

        TradeActionResponse response = tradeService.saveBuyerAddress(tradeId, buyerId, request());

        assertThat(response.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(response.getMessage()).isEqualTo("구매자 배송지가 저장되었습니다");
        assertThat(trade.getBuyerRecipientName()).isEqualTo("구매자");
        assertThat(trade.getBuyerPhoneNumber()).isEqualTo("01012345678");
        assertThat(trade.getBuyerAddressLine()).isEqualTo("서울 강남구 테헤란로 1");
        assertThat(trade.getBuyerAddressDetail()).isEqualTo("101호");
        assertThat(trade.getBuyerCity()).isEqualTo("서울");
        assertThat(trade.getBuyerAdminArea()).isEqualTo("강남구");
        assertThat(trade.getBuyerCountry()).isEqualTo("KR");
        assertThat(trade.getBuyerPostcode()).isEqualTo("06236");
        verify(userClient).getSellerAddress(buyerId, addressId);
    }

    @Test
    void rejectsWhenPaymentAlreadyBound() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT);
        set(trade, "paymentUuid", UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"));
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        assertThatThrownBy(() -> tradeService.saveBuyerAddress(tradeId, buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_BUYER_ADDRESS_NOT_UPDATABLE);
    }

    @Test
    void rejectsSeller() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId))
                .thenReturn(Optional.of(trade(TradePhase.AWAITING_PAYMENT)));

        assertThatThrownBy(() -> tradeService.saveBuyerAddress(tradeId, sellerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
    }

    @Test
    void rejectsWhenNotAwaitingPayment() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId))
                .thenReturn(Optional.of(trade(TradePhase.REQUESTED)));

        assertThatThrownBy(() -> tradeService.saveBuyerAddress(tradeId, buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_BUYER_ADDRESS_NOT_UPDATABLE);
    }

    @Test
    void rejectsInvalidAddress() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId))
                .thenReturn(Optional.of(trade(TradePhase.AWAITING_PAYMENT)));
        when(userClient.getSellerAddress(buyerId, addressId))
                .thenThrow(new BusinessException(ErrorCode.INVALID_REQUEST));

        assertThatThrownBy(() -> tradeService.saveBuyerAddress(tradeId, buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    private TradeBuyerAddressRequest request() {
        TradeBuyerAddressRequest request = new TradeBuyerAddressRequest();
        request.setAddressId(addressId);
        return request;
    }

    private SellerAddress buyerAddress() {
        return new SellerAddress(
                addressId,
                "구매자",
                "01012345678",
                "서울 강남구 테헤란로 1",
                "101호",
                "서울",
                "강남구",
                "KR",
                "06236"
        );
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
