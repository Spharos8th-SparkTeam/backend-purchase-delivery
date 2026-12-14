package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.shipment.entity.Shipment;
import com.spark.backend_purchase_delivery.shipment.enums.ShipmentStatus;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServiceConfirmTest {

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

    @Test
    void buyerConfirmsDeliveredTrade() throws Exception {
        Trade trade = trade(TradePhase.DELIVERED);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(shipmentRepository.findByTradeUuid(tradeId)).thenReturn(Optional.empty());

        TradeActionResponse response = tradeService.confirmTrade(tradeId, buyerId);

        assertThat(response.getTradeId()).isEqualTo(tradeId);
        assertThat(response.getPhase()).isEqualTo(TradePhase.CONFIRMED);
        assertThat(response.getMessage()).isEqualTo("구매가 확정되었습니다");
        assertThat(trade.getPhase()).isEqualTo(TradePhase.CONFIRMED);
        assertThat(trade.getConfirmedAt()).isNotNull();

        ArgumentCaptor<TradeStatusLog> captor = ArgumentCaptor.forClass(TradeStatusLog.class);
        verify(tradeStatusLogRepository).save(captor.capture());
        TradeStatusLog log = captor.getValue();
        assertThat(log.getFromPhase()).isEqualTo(TradePhase.DELIVERED);
        assertThat(log.getToPhase()).isEqualTo(TradePhase.CONFIRMED);
        assertThat(log.getActorUuid()).isEqualTo(buyerId);
        assertThat(log.getReasonText()).isEqualTo("구매 확정");
        assertThat(log.getTradeUuid()).isEqualTo(tradeId);
    }

    @Test
    void buyerConfirmsShippingTradeMarksShipmentDelivered() throws Exception {
        Trade trade = trade(TradePhase.SHIPPING);
        Shipment shipment = Shipment.register(tradeId, "CJ", "1234567890", java.time.LocalDateTime.now().minusDays(1));
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(shipmentRepository.findByTradeUuid(tradeId)).thenReturn(Optional.of(shipment));

        TradeActionResponse response = tradeService.confirmTrade(tradeId, buyerId);

        assertThat(response.getPhase()).isEqualTo(TradePhase.CONFIRMED);
        assertThat(trade.getPhase()).isEqualTo(TradePhase.CONFIRMED);
        assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.DELIVERED);
        assertThat(shipment.getDeliveredAt()).isNotNull();
        assertThat(shipment.getDeliveredAt()).isEqualTo(trade.getConfirmedAt());
        verify(shipmentRepository).save(shipment);
    }

    @Test
    void sellerCannotConfirm() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.DELIVERED)));

        assertThatThrownBy(() -> tradeService.confirmTrade(tradeId, sellerId))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
        verify(tradeStatusLogRepository, never()).save(any());
    }

    @Test
    void buyerConfirmsPaidTradeWithoutShipment() throws Exception {
        Trade trade = trade(TradePhase.PAID);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));
        when(shipmentRepository.findByTradeUuid(tradeId)).thenReturn(Optional.empty());

        TradeActionResponse response = tradeService.confirmTrade(tradeId, buyerId);

        assertThat(response.getPhase()).isEqualTo(TradePhase.CONFIRMED);
        assertThat(trade.getDeliveredAt()).isNotNull();
        assertThat(trade.getConfirmedAt()).isEqualTo(trade.getDeliveredAt());
        verify(shipmentRepository, never()).save(any());
    }

    @Test
    void unpaidTradeCannotBeConfirmed() throws Exception {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade(TradePhase.REQUESTED)));

        assertThatThrownBy(() -> tradeService.confirmTrade(tradeId, buyerId))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_CONFIRMABLE);
        verify(tradeStatusLogRepository, never()).save(any());
    }

    @Test
    void missingTradeReturnsNotFound() {
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tradeService.confirmTrade(tradeId, buyerId))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_FOUND);
    }

    @Test
    void rejectsConfirmWhenRefunded() throws Exception {
        Trade trade = trade(TradePhase.PAID);
        set(trade, "paymentStatus", TradePaymentStatus.REFUNDED);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        assertThatThrownBy(() -> tradeService.confirmTrade(tradeId, buyerId))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_PAYMENT_REFUNDED);
        verify(tradeStatusLogRepository, never()).save(any());
    }

    private Trade trade(TradePhase phase) throws Exception {
        Constructor<Trade> constructor = Trade.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Trade trade = constructor.newInstance();
        set(trade, "tradeUuid", tradeId);
        set(trade, "buyerUuid", buyerId);
        set(trade, "sellerUuid", sellerId);
        set(trade, "phase", phase);
        set(trade, "paymentStatus", TradePaymentStatus.PAID);
        return trade;
    }

    private void set(Trade trade, String name, Object value) throws Exception {
        Field field = Trade.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(trade, value);
    }
}
