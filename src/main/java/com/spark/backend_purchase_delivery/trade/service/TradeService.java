package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeCancelRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeDetailResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeStatusLogResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeSummaryResponse;
import com.spark.backend_purchase_delivery.trade.entity.CancelReason;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TradeService {

    // 결제 완료 이후 내역만 노출 (수락/결제 대기 제외, 결제 전 취소는 paidAt으로 제외)
    private static final Set<TradePhase> DIRECT_CANCEL_PHASES = EnumSet.of(
            TradePhase.REQUESTED,
            TradePhase.AWAITING_PAYMENT
    );

    private static final Set<TradePhase> LIST_VISIBLE_PHASES = EnumSet.of(
            TradePhase.PAID,
            TradePhase.SHIPPING,
            TradePhase.DELIVERED,
            TradePhase.CONFIRMED,
            TradePhase.CANCEL_REQUESTED,
            TradePhase.CANCELED
    );

    private final TradeRepository tradeRepository;
    private final TradeStatusLogRepository tradeStatusLogRepository;
    private final CancelReasonRepository cancelReasonRepository;

    public List<TradeSummaryResponse> getPurchaseTrades(UUID memberId) {
        return tradeRepository
                .findByBuyerUuidAndPhaseInAndPaidAtIsNotNullOrderByCreatedAtDesc(memberId, LIST_VISIBLE_PHASES)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    public List<TradeSummaryResponse> getSellTrades(UUID memberId) {
        return tradeRepository
                .findBySellerUuidAndPhaseInAndPaidAtIsNotNullOrderByCreatedAtDesc(memberId, LIST_VISIBLE_PHASES)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    public TradeDetailResponse getTradeDetail(UUID tradeId, UUID memberId) {
        Trade trade = getTradeOrThrow(tradeId);
        validateParticipant(trade, memberId);

        List<TradeStatusLogResponse> statusLogs = tradeStatusLogRepository
                .findByTradeUuidOrderByOccurredAtAsc(trade.getTradeUuid())
                .stream()
                .map(this::toStatusLog)
                .toList();

        return toDetail(trade, statusLogs);
    }

    @Transactional
    public TradeActionResponse confirmTrade(UUID tradeId, UUID memberId) {
        Trade trade = getTradeForUpdate(tradeId);
        if (!trade.isBuyer(memberId)) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
        if (trade.getPhase() != TradePhase.DELIVERED) {
            throw new BusinessException(ErrorCode.TRADE_NOT_CONFIRMABLE);
        }

        LocalDateTime confirmedAt = LocalDateTime.now();
        trade.markConfirmed(confirmedAt);
        saveStatusLog(
                TradePhase.DELIVERED,
                TradePhase.CONFIRMED,
                memberId,
                "구매 확정",
                trade.getTradeUuid(),
                confirmedAt
        );

        return actionResponse(trade, "구매가 확정되었습니다");
    }

    @Transactional
    public TradeActionResponse cancelTrade(UUID tradeId, UUID memberId, TradeCancelRequest request) {
        Trade trade = getTradeForUpdate(tradeId);
        validateParticipant(trade, memberId);
        CancelReason reason = cancelReasonRepository.findByReasonCode(request.getCancelReasonCode())
                .orElseThrow(() -> new BusinessException(ErrorCode.CANCEL_REASON_NOT_FOUND));

        LocalDateTime now = LocalDateTime.now();
        TradePhase fromPhase = trade.getPhase();
        if (DIRECT_CANCEL_PHASES.contains(fromPhase)) {
            trade.markCanceled(memberId, reason.getReasonCode(), request.getCancelDetail(), now);
            saveStatusLog(fromPhase, TradePhase.CANCELED, memberId, "거래 취소", trade.getTradeUuid(), now);
            return actionResponse(trade, "거래가 취소되었습니다");
        }
        if (fromPhase == TradePhase.DELIVERED) {
            trade.markCancelRequested(memberId, reason.getReasonCode(), request.getCancelDetail(), now);
            saveStatusLog(fromPhase, TradePhase.CANCEL_REQUESTED, memberId, "취소 요청", trade.getTradeUuid(), now);
            return actionResponse(trade, "취소 요청이 접수되었습니다");
        }
        throw new BusinessException(ErrorCode.TRADE_NOT_CANCELABLE);
    }

    private Trade getTradeOrThrow(UUID tradeId) {
        return tradeRepository.findByTradeUuid(tradeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TRADE_NOT_FOUND));
    }

    private Trade getTradeForUpdate(UUID tradeId) {
        return tradeRepository.findByTradeUuidForUpdate(tradeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TRADE_NOT_FOUND));
    }

    private void saveStatusLog(
            TradePhase fromPhase,
            TradePhase toPhase,
            UUID actorId,
            String reasonText,
            UUID tradeId,
            LocalDateTime occurredAt
    ) {
        tradeStatusLogRepository.save(TradeStatusLog.record(
                fromPhase,
                toPhase,
                actorId,
                reasonText,
                tradeId,
                occurredAt
        ));
    }

    private TradeActionResponse actionResponse(Trade trade, String message) {
        return TradeActionResponse.builder()
                .tradeId(trade.getTradeUuid())
                .phase(trade.getPhase())
                .message(message)
                .build();
    }

    private void validateParticipant(Trade trade, UUID memberId) {
        if (!trade.isParticipant(memberId)) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
    }

    private TradeSummaryResponse toSummary(Trade trade) {
        return TradeSummaryResponse.builder()
                .tradeId(trade.getTradeUuid())
                .productId(trade.getProductUuid())
                .productTitle(trade.getProductTitle())
                .productThumbnailKey(trade.getProductThumbnailKey())
                .productPriceAmount(trade.getProductPriceAmount())
                .phase(trade.getPhase())
                .createdAt(trade.getCreatedAt())
                .build();
    }

    private TradeDetailResponse toDetail(Trade trade, List<TradeStatusLogResponse> statusLogs) {
        return TradeDetailResponse.builder()
                .tradeId(trade.getTradeUuid())
                .productId(trade.getProductUuid())
                .sellerId(trade.getSellerUuid())
                .buyerId(trade.getBuyerUuid())
                .phase(trade.getPhase())
                .paymentStatus(trade.getPaymentStatus())
                .sellerNickname(trade.getSellerNickname())
                .buyerNickname(trade.getBuyerNickname())
                .productTitle(trade.getProductTitle())
                .productThumbnailKey(trade.getProductThumbnailKey())
                .productPriceAmount(trade.getProductPriceAmount())
                .deliveryFeeAmount(trade.getDeliveryFeeAmount())
                .buyerRecipientName(trade.getBuyerRecipientName())
                .buyerAddressLine(trade.getBuyerAddressLine())
                .buyerAddressDetail(trade.getBuyerAddressDetail())
                .buyerPostcode(trade.getBuyerPostcode())
                .paidAt(trade.getPaidAt())
                .deliveredAt(trade.getDeliveredAt())
                .confirmedAt(trade.getConfirmedAt())
                .createdAt(trade.getCreatedAt())
                .updatedAt(trade.getUpdatedAt())
                .statusLogs(statusLogs)
                .build();
    }

    private TradeStatusLogResponse toStatusLog(TradeStatusLog log) {
        return TradeStatusLogResponse.builder()
                .fromPhase(log.getFromPhase())
                .toPhase(log.getToPhase())
                .actorId(log.getActorUuid())
                .reasonText(log.getReasonText())
                .occurredAt(log.getOccurredAt())
                .build();
    }
}
