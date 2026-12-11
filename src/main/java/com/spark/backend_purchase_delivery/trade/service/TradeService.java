package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.SellerAddress;
import com.spark.backend_purchase_delivery.common.client.ChatRoomSnapshot;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.ProductSnapshot;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.shipment.enums.ShipmentStatus;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeAcceptRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeCancelRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentBindRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentSucceededRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeDetailResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradePaymentApplyResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeStatusLogResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeSummaryResponse;
import com.spark.backend_purchase_delivery.trade.entity.CancelReason;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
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

    private static final Set<TradePhase> ADMIN_CANCEL_PHASES = EnumSet.of(
            TradePhase.PAID,
            TradePhase.SHIPPING,
            TradePhase.DELIVERED
    );

    private static final Set<TradePhase> CONFIRMABLE_PHASES = EnumSet.of(
            TradePhase.PAID,
            TradePhase.SHIPPING,
            TradePhase.DELIVERED
    );

    private static final Set<TradePhase> LIST_VISIBLE_PHASES = EnumSet.of(
            TradePhase.PAID,
            TradePhase.SHIPPING,
            TradePhase.DELIVERED,
            TradePhase.CONFIRMED,
            TradePhase.CANCEL_REQUESTED,
            TradePhase.CANCELED
    );

    private static final String ON_SALE = "ON_SALE";

    private final TradeRepository tradeRepository;
    private final TradeStatusLogRepository tradeStatusLogRepository;
    private final CancelReasonRepository cancelReasonRepository;
    private final ShipmentRepository shipmentRepository;
    private final ProductClient productClient;
    private final UserClient userClient;
    private final ChatClient chatClient;
    private final PaymentClient paymentClient;
    private final TradeMessageOutboxRepository tradeMessageOutboxRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    @Transactional
    public TradeActionResponse requestTrade(UUID buyerId, TradeRequest request) {
        ProductSnapshot product = productClient.getProduct(request.getProductId());
        if (!ON_SALE.equals(product.status())) {
            throw new BusinessException(ErrorCode.PRODUCT_NOT_ON_SALE);
        }
        if (buyerId.equals(product.sellerId())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        if (product.title() == null || product.title().isBlank()
                || product.thumbnailFileName() == null || product.thumbnailFileName().isBlank()) {
            throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
        }
        ChatRoomSnapshot room = chatClient.getRoom(request.getChatRoomId());
        if (!buyerId.equals(room.buyerId())
                || !product.sellerId().equals(room.sellerId())
                || !product.productId().equals(room.productId())) {
            throw new BusinessException(ErrorCode.CHAT_ROOM_MISMATCH);
        }

        Trade trade = Trade.request(
                buyerId,
                product.sellerId(),
                product.productId(),
                product.title(),
                product.thumbnailFileName(),
                product.price(),
                request.getBuyerNickname(),
                request.getSellerNickname()
        );
        tradeRepository.save(trade);
        tradeStatusLogRepository.save(TradeStatusLog.record(
                null,
                TradePhase.REQUESTED,
                buyerId,
                "구매 신청",
                trade.getTradeUuid(),
                LocalDateTime.now()
        ));
        queueMessage(
                trade.getTradeUuid(),
                request.getChatRoomId(),
                TradeMessageCode.PURCHASE_REQUEST,
                purchaseRequestContent(product),
                buyerId
        );
        return TradeActionResponse.builder()
                .tradeId(trade.getTradeUuid())
                .phase(TradePhase.REQUESTED)
                .message("구매를 신청했습니다")
                .build();
    }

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
        if (!CONFIRMABLE_PHASES.contains(trade.getPhase())) {
            throw new BusinessException(ErrorCode.TRADE_NOT_CONFIRMABLE);
        }

        LocalDateTime confirmedAt = LocalDateTime.now();
        TradePhase fromPhase = trade.getPhase();
        if (fromPhase != TradePhase.DELIVERED) {
            trade.markDelivered(confirmedAt);
            saveStatusLog(
                    fromPhase,
                    TradePhase.DELIVERED,
                    memberId,
                    "수령 확인으로 배송 완료 처리",
                    trade.getTradeUuid(),
                    confirmedAt
            );
        }
        markShipmentDelivered(trade.getTradeUuid(), confirmedAt);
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

    private void markShipmentDelivered(UUID tradeId, LocalDateTime deliveredAt) {
        shipmentRepository.findByTradeUuid(tradeId).ifPresent(shipment -> {
            if (shipment.getStatus() != ShipmentStatus.DELIVERED) {
                shipment.markDelivered(deliveredAt);
                shipmentRepository.save(shipment);
            }
        });
    }

    @Transactional
    public TradeActionResponse acceptTrade(UUID tradeId, UUID sellerId, TradeAcceptRequest request) {
        Trade trade = getTradeForUpdate(tradeId);
        if (!sellerId.equals(trade.getSellerUuid())) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
        if (trade.getPhase() != TradePhase.REQUESTED) {
            throw new BusinessException(ErrorCode.TRADE_NOT_ACCEPTABLE);
        }
        SellerAddress address = userClient.getSellerAddress(sellerId, request.getAddressId());
        UUID chatRoomId = chatRoomId(tradeId);
        LocalDateTime acceptedAt = LocalDateTime.now();
        trade.markAccepted(
                acceptedAt,
                address.recipientName(),
                address.addressLine(),
                address.addressDetail(),
                address.postcode()
        );
        saveStatusLog(
                TradePhase.REQUESTED,
                TradePhase.AWAITING_PAYMENT,
                sellerId,
                "구매 수락",
                trade.getTradeUuid(),
                acceptedAt
        );
        queueMessage(
                trade.getTradeUuid(),
                chatRoomId,
                TradeMessageCode.PAYMENT_REQUEST,
                "판매자가 구매를 승인했어요. 결제를 진행해 주세요.",
                sellerId
        );
        return acceptResponse(trade);
    }

    @Transactional
    public TradeActionResponse rejectTrade(UUID tradeId, UUID sellerId) {
        Trade trade = getTradeForUpdate(tradeId);
        if (!sellerId.equals(trade.getSellerUuid())) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
        if (trade.getPhase() != TradePhase.REQUESTED) {
            throw new BusinessException(ErrorCode.TRADE_NOT_REJECTABLE);
        }
        UUID chatRoomId = chatRoomId(tradeId);
        LocalDateTime rejectedAt = LocalDateTime.now();
        trade.markCanceled(sellerId, null, null, rejectedAt);
        saveStatusLog(
                TradePhase.REQUESTED,
                TradePhase.CANCELED,
                sellerId,
                "구매 거절",
                trade.getTradeUuid(),
                rejectedAt
        );
        queueMessage(
                trade.getTradeUuid(),
                chatRoomId,
                TradeMessageCode.PURCHASE_REJECTED,
                "판매자가 구매 신청을 거절했습니다. 상품은 판매중으로 유지됩니다.",
                sellerId
        );
        return actionResponse(trade, "구매 신청을 거절했습니다");
    }

    // 결제 HTTP는 TX/락 밖에서 호출한다. 미리보기 TX와 확정 TX를 분리한다.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public TradeActionResponse cancelTrade(UUID tradeId, UUID memberId, TradeCancelRequest request) {
        CancelPreview preview = transactionTemplate.execute(status -> {
            Trade trade = getTradeOrThrow(tradeId);
            validateParticipant(trade, memberId);
            CancelReason reason = cancelReasonRepository.findByReasonCode(request.getCancelReasonCode())
                    .orElseThrow(() -> new BusinessException(ErrorCode.CANCEL_REASON_NOT_FOUND));
            return new CancelPreview(
                    trade.getPhase(),
                    trade.getPaymentUuid(),
                    trade.getBuyerUuid(),
                    reason.getReasonCode(),
                    request.getCancelDetail()
            );
        });

        if (preview.phase() == TradePhase.AWAITING_PAYMENT && preview.paymentUuid() != null) {
            paymentClient.cancelPayment(preview.paymentUuid(), preview.buyerUuid());
        }

        return transactionTemplate.execute(status -> {
            Trade trade = getTradeForUpdate(tradeId);
            validateParticipant(trade, memberId);
            LocalDateTime now = LocalDateTime.now();
            TradePhase fromPhase = trade.getPhase();
            if (DIRECT_CANCEL_PHASES.contains(fromPhase)) {
                trade.markCanceled(memberId, preview.reasonCode(), preview.cancelDetail(), now);
                saveStatusLog(fromPhase, TradePhase.CANCELED, memberId, "거래 취소", trade.getTradeUuid(), now);
                return actionResponse(trade, "거래가 취소되었습니다");
            }
            if (ADMIN_CANCEL_PHASES.contains(fromPhase)) {
                trade.markCancelRequested(memberId, preview.reasonCode(), preview.cancelDetail(), now);
                saveStatusLog(fromPhase, TradePhase.CANCEL_REQUESTED, memberId, "취소 요청", trade.getTradeUuid(), now);
                return actionResponse(trade, "취소 요청이 접수되었습니다");
            }
            throw new BusinessException(ErrorCode.TRADE_NOT_CANCELABLE);
        });
    }

    // 이전 Checkout이 있으면 TX 밖에서 expire한 뒤 새 paymentUuid를 연결한다.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public TradePaymentApplyResponse bindPayment(UUID tradeId, UUID memberId, TradePaymentBindRequest request) {
        UUID newPaymentUuid = request.getPaymentUuid();
        BindPreview preview = transactionTemplate.execute(status -> {
            Trade trade = getTradeForUpdate(tradeId);
            if (!trade.isBuyer(memberId)) {
                throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
            }
            if (trade.getPhase() != TradePhase.AWAITING_PAYMENT) {
                throw new BusinessException(ErrorCode.TRADE_NOT_PAYABLE);
            }
            return new BindPreview(trade.getPaymentUuid(), trade.getBuyerUuid());
        });

        if (newPaymentUuid.equals(preview.paymentUuid())) {
            return TradePaymentApplyResponse.builder()
                    .tradeId(tradeId)
                    .phase(TradePhase.AWAITING_PAYMENT)
                    .applied(true)
                    .message("결제 요청이 거래에 연결되었습니다")
                    .build();
        }

        if (preview.paymentUuid() != null) {
            paymentClient.cancelPayment(preview.paymentUuid(), preview.buyerUuid());
        }

        return transactionTemplate.execute(status -> {
            Trade trade = getTradeForUpdate(tradeId);
            if (!trade.isBuyer(memberId)) {
                throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
            }
            if (trade.getPhase() != TradePhase.AWAITING_PAYMENT) {
                throw new BusinessException(ErrorCode.TRADE_NOT_PAYABLE);
            }
            trade.bindPayment(newPaymentUuid);
            return TradePaymentApplyResponse.builder()
                    .tradeId(trade.getTradeUuid())
                    .phase(trade.getPhase())
                    .applied(true)
                    .message("결제 요청이 거래에 연결되었습니다")
                    .build();
        });
    }

    @Transactional
    public TradePaymentApplyResponse applyPaymentSucceeded(
            UUID tradeId,
            UUID memberId,
            TradePaymentSucceededRequest request
    ) {
        Trade trade = getTradeForUpdate(tradeId);
        if (!trade.isBuyer(memberId)) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
        if (trade.getPhase() == TradePhase.CANCELED) {
            return TradePaymentApplyResponse.builder()
                    .tradeId(trade.getTradeUuid())
                    .phase(TradePhase.CANCELED)
                    .applied(false)
                    .message("거래가 이미 취소되어 결제 완료를 반영하지 않습니다")
                    .build();
        }
        if (trade.getPhase() == TradePhase.PAID
                && request.getPaymentUuid().equals(trade.getPaymentUuid())
                && trade.getPaidAt() != null) {
            return TradePaymentApplyResponse.builder()
                    .tradeId(trade.getTradeUuid())
                    .phase(TradePhase.PAID)
                    .applied(true)
                    .message("이미 결제 완료가 반영된 거래입니다")
                    .build();
        }
        if (trade.getPhase() != TradePhase.AWAITING_PAYMENT) {
            throw new BusinessException(ErrorCode.TRADE_NOT_PAYABLE);
        }
        // cancel expire 대상과 승인 결제를 맞추려면 사전 bind가 필요하다
        if (trade.getPaymentUuid() == null
                || !request.getPaymentUuid().equals(trade.getPaymentUuid())) {
            throw new BusinessException(ErrorCode.TRADE_NOT_PAYABLE);
        }

        LocalDateTime paidAt = LocalDateTime.ofInstant(request.getPaidAt(), ZoneId.systemDefault());
        TradePhase fromPhase = trade.getPhase();
        trade.markPaid(request.getPaymentUuid(), paidAt);
        saveStatusLog(
                fromPhase,
                TradePhase.PAID,
                memberId,
                "결제 완료",
                trade.getTradeUuid(),
                paidAt
        );
        return TradePaymentApplyResponse.builder()
                .tradeId(trade.getTradeUuid())
                .phase(TradePhase.PAID)
                .applied(true)
                .message("결제 완료가 거래에 반영되었습니다")
                .build();
    }

    private record CancelPreview(
            TradePhase phase,
            UUID paymentUuid,
            UUID buyerUuid,
            String reasonCode,
            String cancelDetail
    ) {
    }

    private record BindPreview(UUID paymentUuid, UUID buyerUuid) {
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

    private TradeActionResponse acceptResponse(Trade trade) {
        BigDecimal price = trade.getProductPriceAmount();
        BigDecimal fee = price.multiply(trade.getFeeRatePercent())
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        return TradeActionResponse.builder()
                .tradeId(trade.getTradeUuid())
                .phase(trade.getPhase())
                .message("구매를 수락했습니다")
                .productPriceAmount(price)
                .feeRatePercent(trade.getFeeRatePercent())
                .feeAmount(fee)
                .netAmount(price.subtract(fee))
                .build();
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

    private UUID chatRoomId(UUID tradeId) {
        return tradeMessageOutboxRepository
                .findByTradeUuidAndSystemCode(tradeId, TradeMessageCode.PURCHASE_REQUEST)
                .map(TradeMessageOutbox::getChatRoomUuid)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHAT_ROOM_MISMATCH));
    }

    private void queueMessage(
            UUID tradeId,
            UUID chatRoomId,
            TradeMessageCode systemCode,
            String content,
            UUID actorId
    ) {
        tradeMessageOutboxRepository.save(
                TradeMessageOutbox.pending(tradeId, chatRoomId, systemCode, content, actorId)
        );
        eventPublisher.publishEvent(new QueuedTradeMessage(tradeId, systemCode));
    }

    private String purchaseRequestContent(ProductSnapshot product) {
        return product.title()
                + " · $"
                + product.price().stripTrailingZeros().toPlainString()
                + " 구매를 신청합니다. 판매 승인을 부탁드려요.";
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
