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
import com.spark.backend_purchase_delivery.trade.dto.request.TradeBuyerAddressRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeCancelRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentBindRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeCountResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeDetailResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradePaymentApplyResponse;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

    public TradeCountResponse getTradeCounts(UUID memberId) {
        return TradeCountResponse.builder()
                .purchaseCount(tradeRepository.countByBuyerUuidAndPhaseInAndPaidAtIsNotNull(
                        memberId,
                        LIST_VISIBLE_PHASES
                ))
                .saleCount(tradeRepository.countBySellerUuidAndPhaseInAndPaidAtIsNotNull(
                        memberId,
                        LIST_VISIBLE_PHASES
                ))
                .build();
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
        if (trade.getPaymentStatus() == TradePaymentStatus.REFUNDED) {
            throw new BusinessException(ErrorCode.TRADE_PAYMENT_REFUNDED);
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
                address.phoneNumber(),
                address.addressLine(),
                address.addressDetail(),
                address.city(),
                address.adminArea(),
                address.country(),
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

    @Transactional
    public TradeActionResponse cancelTrade(UUID tradeId, UUID memberId, TradeCancelRequest request) {
        Trade trade = getTradeForUpdate(tradeId);
        validateParticipant(trade, memberId);
        CancelReason reason = cancelReasonRepository.findByReasonCode(request.getCancelReasonCode())
                .orElseThrow(() -> new BusinessException(ErrorCode.CANCEL_REASON_NOT_FOUND));

        LocalDateTime now = LocalDateTime.now();
        TradePhase fromPhase = trade.getPhase();
        if (DIRECT_CANCEL_PHASES.contains(fromPhase)) {
            // paymentUuid가 있으면 Checkout이 열린 상태. expire 성공 후에만 CANCELED로 확정한다.
            // null이면 Checkout 전(payment-bound 전)으로 보고 거래만 취소한다.
            if (fromPhase == TradePhase.AWAITING_PAYMENT && trade.getPaymentUuid() != null) {
                paymentClient.cancelPayment(trade.getPaymentUuid(), trade.getBuyerUuid());
            }
            trade.markCanceled(memberId, reason.getReasonCode(), request.getCancelDetail(), now);
            saveStatusLog(fromPhase, TradePhase.CANCELED, memberId, "거래 취소", trade.getTradeUuid(), now);
            return actionResponse(trade, "거래가 취소되었습니다");
        }
        if (ADMIN_CANCEL_PHASES.contains(fromPhase)) {
            trade.markCancelRequested(memberId, reason.getReasonCode(), request.getCancelDetail(), now);
            saveStatusLog(fromPhase, TradePhase.CANCEL_REQUESTED, memberId, "취소 요청", trade.getTradeUuid(), now);
            return actionResponse(trade, "취소 요청이 접수되었습니다");
        }
        throw new BusinessException(ErrorCode.TRADE_NOT_CANCELABLE);
    }

    @Transactional
    public TradeActionResponse saveBuyerAddress(
            UUID tradeId,
            UUID memberId,
            TradeBuyerAddressRequest request
    ) {
        Trade trade = getTradeForUpdate(tradeId);
        if (!trade.isBuyer(memberId)) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
        if (trade.getPhase() != TradePhase.AWAITING_PAYMENT) {
            throw new BusinessException(ErrorCode.TRADE_BUYER_ADDRESS_NOT_UPDATABLE);
        }
        // Checkout(payment-bound) 이후에는 배송지 변경을 막는다.
        if (trade.getPaymentUuid() != null) {
            throw new BusinessException(ErrorCode.TRADE_BUYER_ADDRESS_NOT_UPDATABLE);
        }
        SellerAddress address = userClient.getSellerAddress(memberId, request.getAddressId());
        trade.bindBuyerAddress(
                address.recipientName(),
                address.phoneNumber(),
                address.addressLine(),
                address.addressDetail(),
                address.city(),
                address.adminArea(),
                address.country(),
                address.postcode()
        );
        return actionResponse(trade, "구매자 배송지가 저장되었습니다");
    }

    @Transactional
    public TradePaymentApplyResponse bindPayment(UUID tradeId, UUID memberId, TradePaymentBindRequest request) {
        Trade trade = getTradeForUpdate(tradeId);
        if (!trade.isBuyer(memberId)) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
        if (trade.getPhase() != TradePhase.AWAITING_PAYMENT) {
            throw new BusinessException(ErrorCode.TRADE_NOT_PAYABLE);
        }
        if (!trade.hasBuyerAddress()) {
            throw new BusinessException(ErrorCode.TRADE_BUYER_ADDRESS_REQUIRED);
        }
        UUID paymentUuid = request.getPaymentUuid();
        if (trade.getPaymentUuid() != null && trade.getPaymentUuid().equals(paymentUuid)) {
            return TradePaymentApplyResponse.builder()
                    .tradeId(trade.getTradeUuid())
                    .phase(trade.getPhase())
                    .applied(true)
                    .message("이미 연결된 결제 요청입니다")
                    .build();
        }
        if (trade.getPaymentUuid() != null) {
            UUID previousPaymentUuid = request.getPreviousPaymentUuid();
            if (previousPaymentUuid == null || !previousPaymentUuid.equals(trade.getPaymentUuid())) {
                throw new BusinessException(ErrorCode.TRADE_NOT_PAYABLE);
            }
            if (!isPaymentRebindable(trade, memberId)) {
                throw new BusinessException(ErrorCode.TRADE_NOT_PAYABLE);
            }
        }
        trade.bindPayment(paymentUuid);
        return TradePaymentApplyResponse.builder()
                .tradeId(trade.getTradeUuid())
                .phase(trade.getPhase())
                .applied(true)
                .message("결제 요청이 거래에 연결되었습니다")
                .build();
    }

    private boolean isPaymentRebindable(Trade trade, UUID buyerId) {
        if (trade.getPaymentStatus() == TradePaymentStatus.FAILED
                || trade.getPaymentStatus() == TradePaymentStatus.CANCELED) {
            return true;
        }
        return paymentClient.isRebindable(trade.getPaymentUuid(), buyerId);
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
                .paymentUuid(trade.getPaymentUuid())
                .sellerNickname(trade.getSellerNickname())
                .buyerNickname(trade.getBuyerNickname())
                .productTitle(trade.getProductTitle())
                .productThumbnailKey(trade.getProductThumbnailKey())
                .productPriceAmount(trade.getProductPriceAmount())
                .deliveryFeeAmount(trade.getDeliveryFeeAmount())
                .buyerRecipientName(trade.getBuyerRecipientName())
                .buyerPhoneNumber(trade.getBuyerPhoneNumber())
                .buyerAddressLine(trade.getBuyerAddressLine())
                .buyerAddressDetail(trade.getBuyerAddressDetail())
                .buyerCity(trade.getBuyerCity())
                .buyerAdminArea(trade.getBuyerAdminArea())
                .buyerCountry(trade.getBuyerCountry())
                .buyerPostcode(trade.getBuyerPostcode())
                .sellerRecipientName(trade.getSellerRecipientName())
                .sellerPhoneNumber(trade.getSellerPhoneNumber())
                .sellerAddressLine(trade.getSellerAddressLine())
                .sellerAddressDetail(trade.getSellerAddressDetail())
                .sellerCity(trade.getSellerCity())
                .sellerAdminArea(trade.getSellerAdminArea())
                .sellerCountry(trade.getSellerCountry())
                .sellerPostcode(trade.getSellerPostcode())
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
