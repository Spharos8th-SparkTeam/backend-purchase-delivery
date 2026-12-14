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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TradePaymentEventService {

    public static final String EVENT_PAYMENT_SUCCEEDED = "PAYMENT_SUCCEEDED";
    public static final String EVENT_PAYMENT_REFUNDED = "PAYMENT_REFUNDED";
    public static final String EVENT_PAYMENT_FAILED = "PAYMENT_FAILED";
    public static final String EVENT_PAYMENT_EXPIRED = "PAYMENT_EXPIRED";
    public static final String EVENT_PAYMENT_CANCELED = "PAYMENT_CANCELED";

    public static final String ANOMALY_CANCELED_TRADE_PAID = "CANCELED_TRADE_PAID";
    public static final String ANOMALY_PAYMENT_UUID_MISMATCH = "PAYMENT_UUID_MISMATCH";
    public static final String ANOMALY_SUCCEEDED_AFTER_REFUND = "SUCCEEDED_AFTER_REFUND";

    private final TradeRepository tradeRepository;
    private final TradeStatusLogRepository tradeStatusLogRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final PaymentAnomalyRepository paymentAnomalyRepository;

    @Transactional
    public void handle(PaymentEventMessage message) {
        if (message == null || message.getEventId() == null || message.getEventType() == null) {
            log.error("결제 이벤트 필수 필드 누락. eventId={}, eventType={}",
                    message == null ? null : message.getEventId(),
                    message == null ? null : message.getEventType());
            throw new IllegalStateException("결제 이벤트 필수 필드 누락");
        }
        if (processedEventRepository.existsById(message.getEventId())) {
            return;
        }

        String eventType = message.getEventType();
        boolean completed;
        if (EVENT_PAYMENT_SUCCEEDED.equals(eventType)) {
            completed = applySucceeded(message);
        } else if (EVENT_PAYMENT_REFUNDED.equals(eventType)) {
            completed = applyRefunded(message);
        } else if (EVENT_PAYMENT_FAILED.equals(eventType)
                || EVENT_PAYMENT_EXPIRED.equals(eventType)
                || EVENT_PAYMENT_CANCELED.equals(eventType)) {
            completed = applyPaymentTerminalFailure(message);
        } else {
            log.warn("지원하지 않는 결제 이벤트 타입. eventId={}, eventType={}",
                    message.getEventId(), eventType);
            completed = true;
        }
        if (completed) {
            markProcessed(message.getEventId(), eventType);
        }
    }

    // true: 반영 또는 의도적 skip → processed 기록. false면 호출부가 예외로 재처리.
    private boolean applySucceeded(PaymentEventMessage message) {
        PaymentEventData data = message.getData();
        if (data == null || data.getTradeUuid() == null || data.getPaymentUuid() == null) {
            log.error("PAYMENT_SUCCEEDED data 누락. eventId={}", message.getEventId());
            throw new IllegalStateException("PAYMENT_SUCCEEDED data 누락. eventId=" + message.getEventId());
        }

        Trade trade = tradeRepository.findByTradeUuidForUpdate(data.getTradeUuid()).orElse(null);
        if (trade == null) {
            log.error("결제 성공 대상 거래 없음. eventId={}, tradeUuid={}",
                    message.getEventId(), data.getTradeUuid());
            throw new IllegalStateException("결제 성공 대상 거래 없음. tradeUuid=" + data.getTradeUuid());
        }
        if (!paymentUuidMatches(trade, data.getPaymentUuid())) {
            recordAnomaly(
                    message,
                    data.getTradeUuid(),
                    data.getPaymentUuid(),
                    ANOMALY_PAYMENT_UUID_MISMATCH,
                    "bound=" + trade.getPaymentUuid() + ", event=" + data.getPaymentUuid()
            );
            log.error(
                    "결제 성공 UUID 불일치. eventId={}, tradeUuid={}, bound={}, event={}",
                    message.getEventId(),
                    data.getTradeUuid(),
                    trade.getPaymentUuid(),
                    data.getPaymentUuid()
            );
            return true;
        }
        if (trade.getPhase() == TradePhase.CANCELED) {
            recordAnomaly(
                    message,
                    data.getTradeUuid(),
                    data.getPaymentUuid(),
                    ANOMALY_CANCELED_TRADE_PAID,
                    "취소 거래에 결제 성공. 수동 환불 대상"
            );
            log.warn(
                    "취소된 거래에 결제 성공 이벤트 수신. 자동 환불 미구현. eventId={}, tradeUuid={}, paymentUuid={}",
                    message.getEventId(),
                    data.getTradeUuid(),
                    data.getPaymentUuid()
            );
            return true;
        }
        // 환불이 먼저 반영된 뒤 DLT에서 과거 SUCCEEDED가 재처리되어도 PAID로 되돌리지 않는다.
        if (trade.getPaymentStatus() == TradePaymentStatus.REFUNDED
                || trade.getPaymentStatus() == TradePaymentStatus.REFUND_PENDING) {
            recordAnomaly(
                    message,
                    data.getTradeUuid(),
                    data.getPaymentUuid(),
                    ANOMALY_SUCCEEDED_AFTER_REFUND,
                    "paymentStatus=" + trade.getPaymentStatus()
            );
            log.warn(
                    "환불 이후 결제 성공 재처리 무시. eventId={}, tradeUuid={}, paymentUuid={}, paymentStatus={}",
                    message.getEventId(),
                    data.getTradeUuid(),
                    data.getPaymentUuid(),
                    trade.getPaymentStatus()
            );
            return true;
        }
        if (trade.getPhase() == TradePhase.PAID
                && data.getPaymentUuid().equals(trade.getPaymentUuid())
                && trade.getPaidAt() != null) {
            return true;
        }
        if (!amountMatches(trade, data.getAmount())) {
            log.error(
                    "결제 금액 불일치로 PAID 미반영. eventId={}, tradeUuid={}, expected={}, actual={}",
                    message.getEventId(),
                    data.getTradeUuid(),
                    expectedAmount(trade),
                    data.getAmount()
            );
            throw new IllegalStateException("결제 금액 불일치. tradeUuid=" + data.getTradeUuid());
        }
        if (trade.getPhase() != TradePhase.AWAITING_PAYMENT) {
            log.warn(
                    "결제 대기 단계가 아니어서 PAID 미반영. eventId={}, tradeUuid={}, phase={}",
                    message.getEventId(),
                    data.getTradeUuid(),
                    trade.getPhase()
            );
            return true;
        }

        LocalDateTime paidAt = parseInstant(data.getApprovedAt(), message.getOccurredAt());
        TradePhase fromPhase = trade.getPhase();
        trade.markPaid(data.getPaymentUuid(), paidAt);
        tradeStatusLogRepository.save(TradeStatusLog.record(
                fromPhase,
                TradePhase.PAID,
                data.getBuyerUuid(),
                "결제 완료",
                trade.getTradeUuid(),
                paidAt
        ));
        log.info("결제 성공 반영. tradeUuid={}, paymentUuid={}", trade.getTradeUuid(), data.getPaymentUuid());
        return true;
    }

    private boolean applyRefunded(PaymentEventMessage message) {
        PaymentEventData data = message.getData();
        if (data == null || data.getTradeUuid() == null || data.getPaymentUuid() == null) {
            log.error("PAYMENT_REFUNDED data 누락. eventId={}", message.getEventId());
            throw new IllegalStateException("PAYMENT_REFUNDED data 누락. eventId=" + message.getEventId());
        }

        Trade trade = tradeRepository.findByTradeUuidForUpdate(data.getTradeUuid()).orElse(null);
        if (trade == null) {
            log.error("환불 대상 거래 없음. eventId={}, tradeUuid={}",
                    message.getEventId(), data.getTradeUuid());
            throw new IllegalStateException("환불 대상 거래 없음. tradeUuid=" + data.getTradeUuid());
        }
        if (!paymentUuidMatches(trade, data.getPaymentUuid())) {
            recordAnomaly(
                    message,
                    data.getTradeUuid(),
                    data.getPaymentUuid(),
                    ANOMALY_PAYMENT_UUID_MISMATCH,
                    "bound=" + trade.getPaymentUuid() + ", event=" + data.getPaymentUuid()
            );
            log.error(
                    "환불 UUID 불일치. eventId={}, tradeUuid={}, bound={}, event={}",
                    message.getEventId(),
                    data.getTradeUuid(),
                    trade.getPaymentUuid(),
                    data.getPaymentUuid()
            );
            return true;
        }
        trade.markRefunded(data.getPaymentUuid());
        log.info("환불 상태 반영. tradeUuid={}, paymentUuid={}", trade.getTradeUuid(), data.getPaymentUuid());
        return true;
    }

    private boolean applyPaymentTerminalFailure(PaymentEventMessage message) {
        PaymentEventData data = message.getData();
        if (data == null || data.getTradeUuid() == null || data.getPaymentUuid() == null) {
            log.error("결제 실패/만료 data 누락. eventId={}, eventType={}",
                    message.getEventId(), message.getEventType());
            throw new IllegalStateException("결제 실패/만료 data 누락. eventId=" + message.getEventId());
        }

        Trade trade = tradeRepository.findByTradeUuidForUpdate(data.getTradeUuid()).orElse(null);
        if (trade == null) {
            log.error("결제 실패 대상 거래 없음. eventId={}, tradeUuid={}",
                    message.getEventId(), data.getTradeUuid());
            throw new IllegalStateException("결제 실패 대상 거래 없음. tradeUuid=" + data.getTradeUuid());
        }
        if (!paymentUuidMatches(trade, data.getPaymentUuid())) {
            recordAnomaly(
                    message,
                    data.getTradeUuid(),
                    data.getPaymentUuid(),
                    ANOMALY_PAYMENT_UUID_MISMATCH,
                    "bound=" + trade.getPaymentUuid() + ", event=" + data.getPaymentUuid()
            );
            return true;
        }
        if (trade.getPhase() != TradePhase.AWAITING_PAYMENT) {
            return true;
        }
        trade.markPaymentFailed();
        log.info(
                "결제 실패/만료 반영. eventType={}, tradeUuid={}, paymentUuid={}",
                message.getEventType(),
                trade.getTradeUuid(),
                data.getPaymentUuid()
        );
        return true;
    }

    private boolean paymentUuidMatches(Trade trade, UUID eventPaymentUuid) {
        if (trade.getPaymentUuid() == null) {
            return true;
        }
        return trade.getPaymentUuid().equals(eventPaymentUuid);
    }

    private void recordAnomaly(
            PaymentEventMessage message,
            UUID tradeUuid,
            UUID paymentUuid,
            String reason,
            String detail
    ) {
        paymentAnomalyRepository.save(PaymentAnomaly.of(
                message.getEventId(),
                message.getEventType(),
                tradeUuid,
                paymentUuid,
                reason,
                detail,
                LocalDateTime.now(ZoneOffset.UTC)
        ));
    }

    private void markProcessed(UUID eventId, String eventType) {
        if (processedEventRepository.existsById(eventId)) {
            return;
        }
        processedEventRepository.save(ProcessedEvent.of(eventId, eventType, LocalDateTime.now(ZoneOffset.UTC)));
    }

    private boolean amountMatches(Trade trade, BigDecimal amount) {
        if (amount == null) {
            return false;
        }
        return expectedAmount(trade).compareTo(amount) == 0;
    }

    private BigDecimal expectedAmount(Trade trade) {
        return trade.getProductPriceAmount().add(trade.getDeliveryFeeAmount());
    }

    private LocalDateTime parseInstant(String primary, String fallback) {
        String raw = primary != null && !primary.isBlank() ? primary : fallback;
        if (raw == null || raw.isBlank()) {
            return LocalDateTime.now(ZoneOffset.UTC);
        }
        return LocalDateTime.ofInstant(Instant.parse(raw), ZoneOffset.UTC);
    }
}
