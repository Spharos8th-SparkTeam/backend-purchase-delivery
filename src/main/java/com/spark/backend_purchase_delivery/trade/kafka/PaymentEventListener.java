package com.spark.backend_purchase_delivery.trade.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spark.backend_purchase_delivery.trade.dto.kafka.PaymentEventMessage;
import com.spark.backend_purchase_delivery.trade.service.TradePaymentEventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventListener {

    private final ObjectMapper objectMapper;
    private final TradePaymentEventService tradePaymentEventService;

    @KafkaListener(topics = "${app.kafka.payment-events-topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void onPaymentEvent(String payload) {
        try {
            PaymentEventMessage message = objectMapper.readValue(payload, PaymentEventMessage.class);
            tradePaymentEventService.handle(message);
        } catch (Exception exception) {
            log.error("결제 이벤트 소비 실패. payloadLength={}", payload == null ? 0 : payload.length(), exception);
            throw new IllegalStateException("결제 이벤트 소비 실패", exception);
        }
    }
}
