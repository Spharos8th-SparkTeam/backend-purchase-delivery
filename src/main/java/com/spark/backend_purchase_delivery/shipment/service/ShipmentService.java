package com.spark.backend_purchase_delivery.shipment.service;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.shipment.dto.response.ShipmentCheckpointResponse;
import com.spark.backend_purchase_delivery.shipment.dto.response.ShipmentResponse;
import com.spark.backend_purchase_delivery.shipment.entity.Shipment;
import com.spark.backend_purchase_delivery.shipment.entity.ShipmentCheckpoint;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentCheckpointRepository;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShipmentService {

    private final TradeRepository tradeRepository;
    private final ShipmentRepository shipmentRepository;
    private final ShipmentCheckpointRepository shipmentCheckpointRepository;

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
