package com.spark.backend_purchase_delivery.shipment.service;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.shipment.dto.request.ShipmentRegisterRequest;
import com.spark.backend_purchase_delivery.shipment.dto.response.ShipmentCheckpointResponse;
import com.spark.backend_purchase_delivery.shipment.dto.response.ShipmentResponse;
import com.spark.backend_purchase_delivery.shipment.entity.Shipment;
import com.spark.backend_purchase_delivery.shipment.entity.ShipmentCheckpoint;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentCheckpointRepository;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeStatusLog;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShipmentService {

    private final TradeRepository tradeRepository;
    private final ShipmentRepository shipmentRepository;
    private final ShipmentCheckpointRepository shipmentCheckpointRepository;
    private final TradeStatusLogRepository tradeStatusLogRepository;

    @Transactional
    public ShipmentResponse registerShipment(UUID tradeId, UUID memberId, ShipmentRegisterRequest request) {
        Trade trade = tradeRepository.findByTradeUuidForUpdate(tradeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TRADE_NOT_FOUND));
        if (!trade.getSellerUuid().equals(memberId)) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
        if (trade.getPhase() != TradePhase.PAID) {
            throw new BusinessException(ErrorCode.TRADE_NOT_SHIPPABLE);
        }
        if (trade.getPaymentStatus() == TradePaymentStatus.REFUNDED) {
            throw new BusinessException(ErrorCode.TRADE_PAYMENT_REFUNDED);
        }

        LocalDateTime shippedAt = LocalDateTime.now();
        trade.markShipped();
        Shipment shipment = shipmentRepository.save(Shipment.register(
                tradeId,
                request.getCourierName(),
                request.getTrackingNumber(),
                shippedAt
        ));
        tradeStatusLogRepository.save(TradeStatusLog.record(
                TradePhase.PAID,
                TradePhase.SHIPPING,
                memberId,
                "운송장 등록",
                tradeId,
                shippedAt
        ));
        return toResponse(shipment, List.of());
    }

    public ShipmentResponse getShipmentByTradeId(UUID tradeId, UUID memberId) {
        Trade trade = tradeRepository.findByTradeUuid(tradeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TRADE_NOT_FOUND));

        if (!trade.isParticipant(memberId)) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }

        Shipment shipment = shipmentRepository.findByTradeUuid(tradeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHIPMENT_NOT_FOUND));

        List<ShipmentCheckpointResponse> checkpoints = shipmentCheckpointRepository
                .findByShipmentUuidOrderByOccurredAtAsc(shipment.getShipmentUuid())
                .stream()
                .map(this::toCheckpoint)
                .toList();

        return toResponse(shipment, checkpoints);
    }

    private ShipmentResponse toResponse(Shipment shipment, List<ShipmentCheckpointResponse> checkpoints) {
        return ShipmentResponse.builder()
                .shipmentId(shipment.getShipmentUuid())
                .tradeId(shipment.getTradeUuid())
                .courierName(shipment.getCourierName())
                .trackingNumber(shipment.getTrackingNumber())
                .status(shipment.getStatus())
                .shippedAt(shipment.getShippedAt())
                .deliveredAt(shipment.getDeliveredAt())
                .checkpoints(checkpoints)
                .build();
    }

    private ShipmentCheckpointResponse toCheckpoint(ShipmentCheckpoint checkpoint) {
        return ShipmentCheckpointResponse.builder()
                .statusCode(checkpoint.getStatusCode())
                .description(checkpoint.getDescription())
                .occurredAt(checkpoint.getOccurredAt())
                .build();
    }
}
