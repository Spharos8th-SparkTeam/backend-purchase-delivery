package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.trade.dto.kafka.PaymentEventData;
import com.spark.backend_purchase_delivery.trade.dto.kafka.PaymentEventMessage;
import com.spark.backend_purchase_delivery.trade.entity.PaymentAnomaly;
import com.spark.backend_purchase_delivery.trade.entity.ProcessedEvent;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.trade.repository.PaymentAnomalyRepository;
import com.spark.backend_purchase_delivery.trade.repository.ProcessedEventRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradePaymentEventServiceTest {

    @Mock
    private TradeRepository tradeRepository;

    @Mock
    private TradeStatusLogRepository tradeStatusLogRepository;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @Mock
    private PaymentAnomalyRepository paymentAnomalyRepository;

    @InjectMocks
    private TradePaymentEventService tradePaymentEventService;

    private final UUID eventId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID tradeId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private final UUID paymentId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private final UUID otherPaymentId = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private final UUID buyerId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Test
    void marksAwaitingPaymentAsPaid() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", paymentId);
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        tradePaymentEventService.handle(succeededMessage(new BigDecimal("25.00")));

        assertThat(trade.getPhase()).isEqualTo(TradePhase.PAID);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.PAID);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
        assertThat(trade.getPaidAt()).isNotNull();
        verify(tradeStatusLogRepository).save(any(TradeStatusLog.class));
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void recordsAnomalyAndSkipsCanceledTradeOnSucceeded() throws Exception {
        Trade trade = trade(TradePhase.CANCELED, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", paymentId);
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        tradePaymentEventService.handle(succeededMessage(new BigDecimal("25.00")));

        assertThat(trade.getPhase()).isEqualTo(TradePhase.CANCELED);
        verify(tradeStatusLogRepository, never()).save(any());
        verify(processedEventRepository).save(any(ProcessedEvent.class));
        ArgumentCaptor<PaymentAnomaly> anomalyCaptor = ArgumentCaptor.forClass(PaymentAnomaly.class);
        verify(paymentAnomalyRepository).save(anomalyCaptor.capture());
        assertThat(anomalyCaptor.getValue().getReason())
                .isEqualTo(TradePaymentEventService.ANOMALY_CANCELED_TRADE_PAID);
    }

    @Test
    void skipsDuplicateEventId() throws Exception {
        when(processedEventRepository.existsById(eventId)).thenReturn(true);

        tradePaymentEventService.handle(succeededMessage(new BigDecimal("25.00")));

        verify(tradeRepository, never()).findByTradeUuidForUpdate(any());
        verify(processedEventRepository, never()).save(any());
    }

    @Test
    void doesNotMarkProcessedOnAmountMismatch() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", paymentId);
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        assertThatThrownBy(() -> tradePaymentEventService.handle(succeededMessage(new BigDecimal("30.00"))))
                .isInstanceOf(IllegalStateException.class);

        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        verify(tradeStatusLogRepository, never()).save(any());
        verify(processedEventRepository, never()).save(any());
    }

    @Test
    void doesNotMarkProcessedWhenTradeMissing() {
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tradePaymentEventService.handle(succeededMessage(new BigDecimal("25.00"))))
                .isInstanceOf(IllegalStateException.class);

        verify(processedEventRepository, never()).save(any());
    }

    @Test
    void marksRefundedStatusOnly() throws Exception {
        Trade trade = trade(TradePhase.PAID, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", paymentId);
        set(trade, "paymentStatus", TradePaymentStatus.PAID);
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        tradePaymentEventService.handle(refundedMessage());

        assertThat(trade.getPhase()).isEqualTo(TradePhase.PAID);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.REFUNDED);
        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void fillsPaymentUuidOnRefundWhenMissing() throws Exception {
        Trade trade = trade(TradePhase.PAID, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentStatus", TradePaymentStatus.PAID);
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        tradePaymentEventService.handle(refundedMessage());

        assertThat(trade.getPaymentUuid()).isEqualTo(paymentId);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.REFUNDED);
    }

    @Test
    void rejectsSucceededWhenPaymentUuidMismatches() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", otherPaymentId);
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        tradePaymentEventService.handle(succeededMessage(new BigDecimal("25.00")));

        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(trade.getPaymentUuid()).isEqualTo(otherPaymentId);
        verify(tradeStatusLogRepository, never()).save(any());
        ArgumentCaptor<PaymentAnomaly> anomalyCaptor = ArgumentCaptor.forClass(PaymentAnomaly.class);
        verify(paymentAnomalyRepository).save(anomalyCaptor.capture());
        assertThat(anomalyCaptor.getValue().getReason())
                .isEqualTo(TradePaymentEventService.ANOMALY_PAYMENT_UUID_MISMATCH);
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void rejectsRefundWhenPaymentUuidMismatches() throws Exception {
        Trade trade = trade(TradePhase.PAID, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", otherPaymentId);
        set(trade, "paymentStatus", TradePaymentStatus.PAID);
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        tradePaymentEventService.handle(refundedMessage());

        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.PAID);
        assertThat(trade.getPaymentUuid()).isEqualTo(otherPaymentId);
        verify(paymentAnomalyRepository).save(any(PaymentAnomaly.class));
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void marksPaymentFailedOnExpiredEvent() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", paymentId);
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        tradePaymentEventService.handle(terminalMessage(TradePaymentEventService.EVENT_PAYMENT_EXPIRED));

        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.FAILED);
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void isIdempotentForAlreadyPaidSamePayment() throws Exception {
        Trade trade = trade(TradePhase.PAID, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", paymentId);
        set(trade, "paymentStatus", TradePaymentStatus.PAID);
        set(trade, "paidAt", java.time.LocalDateTime.of(2026, 1, 1, 0, 0));
        when(processedEventRepository.existsById(eventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        tradePaymentEventService.handle(succeededMessage(new BigDecimal("25.00")));

        verify(tradeStatusLogRepository, never()).save(any());
        ArgumentCaptor<ProcessedEvent> captor = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processedEventRepository, times(1)).save(captor.capture());
        assertThat(captor.getValue().getEventId()).isEqualTo(eventId);
    }

    @Test
    void doesNotRevertRefundedWhenSucceededIsReprocessed() throws Exception {
        Trade trade = trade(TradePhase.AWAITING_PAYMENT, new BigDecimal("25.00"), BigDecimal.ZERO);
        set(trade, "paymentUuid", paymentId);
        UUID succeededEventId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID refundEventId = UUID.fromString("22222222-2222-2222-2222-222222222222");

        when(processedEventRepository.existsById(refundEventId)).thenReturn(false);
        when(processedEventRepository.existsById(succeededEventId)).thenReturn(false);
        when(tradeRepository.findByTradeUuidForUpdate(tradeId)).thenReturn(Optional.of(trade));

        // 성공 이벤트는 DLT로 빠졌다고 가정하고, 환불이 먼저 반영된 뒤 성공이 재처리된다.
        tradePaymentEventService.handle(refundedMessage(refundEventId));
        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.REFUNDED);

        tradePaymentEventService.handle(succeededMessage(succeededEventId, new BigDecimal("25.00")));

        assertThat(trade.getPhase()).isEqualTo(TradePhase.AWAITING_PAYMENT);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.REFUNDED);
        assertThat(trade.getPaidAt()).isNull();
        verify(tradeStatusLogRepository, never()).save(any());
        ArgumentCaptor<PaymentAnomaly> anomalyCaptor = ArgumentCaptor.forClass(PaymentAnomaly.class);
        verify(paymentAnomalyRepository).save(anomalyCaptor.capture());
        assertThat(anomalyCaptor.getValue().getReason())
                .isEqualTo(TradePaymentEventService.ANOMALY_SUCCEEDED_AFTER_REFUND);
    }

    private PaymentEventMessage succeededMessage(BigDecimal amount) {
        return succeededMessage(eventId, amount);
    }

    private PaymentEventMessage succeededMessage(UUID id, BigDecimal amount) {
        PaymentEventData data = new PaymentEventData();
        data.setPaymentUuid(paymentId);
        data.setTradeUuid(tradeId);
        data.setBuyerUuid(buyerId);
        data.setAmount(amount);
        data.setCurrencyCode("USD");
        data.setStatus("SUCCEEDED");
        data.setApprovedAt("2026-01-01T00:00:00Z");

        PaymentEventMessage message = new PaymentEventMessage();
        message.setEventId(id);
        message.setEventType(TradePaymentEventService.EVENT_PAYMENT_SUCCEEDED);
        message.setEventVersion(1);
        message.setOccurredAt("2026-01-01T00:00:00Z");
        message.setData(data);
        return message;
    }

    private PaymentEventMessage refundedMessage() {
        return refundedMessage(eventId);
    }

    private PaymentEventMessage refundedMessage(UUID id) {
        PaymentEventData data = new PaymentEventData();
        data.setPaymentUuid(paymentId);
        data.setRefundUuid(UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"));
        data.setTradeUuid(tradeId);
        data.setBuyerUuid(buyerId);
        data.setAmount(new BigDecimal("25.00"));
        data.setRefundAmount(new BigDecimal("25.00"));
        data.setCurrencyCode("USD");
        data.setStatus("REFUNDED");
        data.setRefundedAt("2026-01-02T03:04:05Z");

        PaymentEventMessage message = new PaymentEventMessage();
        message.setEventId(id);
        message.setEventType(TradePaymentEventService.EVENT_PAYMENT_REFUNDED);
        message.setEventVersion(1);
        message.setOccurredAt("2026-01-02T03:04:05Z");
        message.setData(data);
        return message;
    }

    private PaymentEventMessage terminalMessage(String eventType) {
        PaymentEventData data = new PaymentEventData();
        data.setPaymentUuid(paymentId);
        data.setTradeUuid(tradeId);
        data.setBuyerUuid(buyerId);
        data.setAmount(new BigDecimal("25.00"));
        data.setCurrencyCode("USD");
        data.setStatus("FAILED");

        PaymentEventMessage message = new PaymentEventMessage();
        message.setEventId(eventId);
        message.setEventType(eventType);
        message.setEventVersion(1);
        message.setOccurredAt("2026-01-01T00:00:00Z");
        message.setData(data);
        return message;
    }

    private Trade trade(TradePhase phase, BigDecimal price, BigDecimal deliveryFee) throws Exception {
        Constructor<Trade> constructor = Trade.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Trade trade = constructor.newInstance();
        set(trade, "tradeUuid", tradeId);
        set(trade, "buyerUuid", buyerId);
        set(trade, "phase", phase);
        set(trade, "paymentStatus", TradePaymentStatus.PENDING);
        set(trade, "productPriceAmount", price);
        set(trade, "deliveryFeeAmount", deliveryFee);
        return trade;
    }

    private void set(Trade trade, String name, Object value) throws Exception {
        Field field = Trade.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(trade, value);
    }
}
