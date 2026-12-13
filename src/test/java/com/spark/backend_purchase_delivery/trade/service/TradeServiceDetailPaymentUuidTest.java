package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeDetailResponse;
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
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServiceDetailPaymentUuidTest {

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

    @Test
    void exposesPaymentUuidOnDetail() throws Exception {
        Trade trade = trade();
        when(tradeRepository.findByTradeUuid(tradeId)).thenReturn(Optional.of(trade));
        when(tradeStatusLogRepository.findByTradeUuidOrderByOccurredAtAsc(tradeId)).thenReturn(List.of());

        TradeDetailResponse response = tradeService.getTradeDetail(tradeId, buyerId);

        assertThat(response.getPaymentUuid()).isEqualTo(paymentId);
        assertThat(response.getPaymentStatus()).isEqualTo(TradePaymentStatus.PAID);
        assertThat(response.getPhase()).isEqualTo(TradePhase.PAID);
    }

    private Trade trade() throws Exception {
        Constructor<Trade> constructor = Trade.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Trade trade = constructor.newInstance();
        set(trade, "tradeUuid", tradeId);
        set(trade, "productUuid", UUID.fromString("33333333-3333-3333-3333-333333333333"));
        set(trade, "buyerUuid", buyerId);
        set(trade, "sellerUuid", sellerId);
        set(trade, "phase", TradePhase.PAID);
        set(trade, "paymentStatus", TradePaymentStatus.PAID);
        set(trade, "paymentUuid", paymentId);
        set(trade, "sellerNickname", "seller");
        set(trade, "buyerNickname", "buyer");
        set(trade, "productTitle", "toy");
        set(trade, "productThumbnailKey", "thumb.png");
        set(trade, "productPriceAmount", new BigDecimal("25.00"));
        set(trade, "deliveryFeeAmount", BigDecimal.ZERO);
        return trade;
    }

    private void set(Trade trade, String name, Object value) throws Exception {
        Field field = Trade.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(trade, value);
    }
}
