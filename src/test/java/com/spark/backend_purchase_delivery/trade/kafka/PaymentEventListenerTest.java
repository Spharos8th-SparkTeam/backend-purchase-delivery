package com.spark.backend_purchase_delivery.trade.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spark.backend_purchase_delivery.trade.dto.kafka.PaymentEventMessage;
import com.spark.backend_purchase_delivery.trade.service.TradePaymentEventService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PaymentEventListenerTest {

    @Mock
    private TradePaymentEventService tradePaymentEventService;

    private PaymentEventListener listener;

    @BeforeEach
    void setUp() {
        listener = new PaymentEventListener(new ObjectMapper(), tradePaymentEventService);
    }

    @Test
    void deserializesPaymentSucceededPayload() {
        String payload = """
                {
                  "eventId": "11111111-1111-1111-1111-111111111111",
                  "eventType": "PAYMENT_SUCCEEDED",
                  "eventVersion": 1,
                  "occurredAt": "2026-01-01T00:00:00Z",
                  "data": {
                    "paymentUuid": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                    "tradeUuid": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
                    "buyerUuid": "cccccccc-cccc-cccc-cccc-cccccccccccc",
                    "productUuid": "dddddddd-dddd-dddd-dddd-dddddddddddd",
                    "amount": 25.00,
                    "currencyCode": "USD",
                    "methodCode": "CARD",
                    "status": "SUCCEEDED",
                    "approvedAt": "2026-01-01T00:00:00Z"
                  }
                }
                """;

        listener.onPaymentEvent(payload);

        ArgumentCaptor<PaymentEventMessage> captor = ArgumentCaptor.forClass(PaymentEventMessage.class);
        verify(tradePaymentEventService).handle(captor.capture());
        PaymentEventMessage message = captor.getValue();
        assertThat(message.getEventId()).isEqualTo(UUID.fromString("11111111-1111-1111-1111-111111111111"));
        assertThat(message.getEventType()).isEqualTo("PAYMENT_SUCCEEDED");
        assertThat(message.getData().getPaymentUuid())
                .isEqualTo(UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"));
        assertThat(message.getData().getTradeUuid())
                .isEqualTo(UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"));
        assertThat(message.getData().getAmount()).isEqualByComparingTo(new BigDecimal("25.00"));
    }

    @Test
    void deserializesPaymentRefundedPayload() {
        String payload = """
                {
                  "eventId": "22222222-2222-2222-2222-222222222222",
                  "eventType": "PAYMENT_REFUNDED",
                  "eventVersion": 1,
                  "occurredAt": "2026-01-02T03:04:05Z",
                  "data": {
                    "paymentUuid": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                    "refundUuid": "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee",
                    "tradeUuid": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
                    "buyerUuid": "cccccccc-cccc-cccc-cccc-cccccccccccc",
                    "productUuid": "dddddddd-dddd-dddd-dddd-dddddddddddd",
                    "amount": 25.00,
                    "refundAmount": 25.00,
                    "currencyCode": "USD",
                    "status": "REFUNDED",
                    "refundedAt": "2026-01-02T03:04:05Z"
                  }
                }
                """;

        listener.onPaymentEvent(payload);

        ArgumentCaptor<PaymentEventMessage> captor = ArgumentCaptor.forClass(PaymentEventMessage.class);
        verify(tradePaymentEventService).handle(captor.capture());
        PaymentEventMessage message = captor.getValue();
        assertThat(message.getEventType()).isEqualTo("PAYMENT_REFUNDED");
        assertThat(message.getData().getRefundUuid())
                .isEqualTo(UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"));
        assertThat(message.getData().getRefundAmount()).isEqualByComparingTo(new BigDecimal("25.00"));
    }
}
