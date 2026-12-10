package com.spark.backend_purchase_delivery.shipment.controller;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import com.spark.backend_purchase_delivery.common.config.SwaggerConfig;
import com.spark.backend_purchase_delivery.shipment.dto.request.ShipmentRegisterRequest;
import com.spark.backend_purchase_delivery.shipment.dto.response.ShipmentResponse;
import com.spark.backend_purchase_delivery.shipment.service.ShipmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Shipment", description = "배송 조회 API")
@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class ShipmentController {

    private final ShipmentService shipmentService;
    private final LoginMember loginMember;

    @Operation(summary = "운송장 등록")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @SecurityRequirement(name = SwaggerConfig.MEMBER_UUID_SCHEME)
    @SecurityRequirement(name = SwaggerConfig.INTERNAL_TOKEN_SCHEME)
    @PostMapping("/{tradeId}/shipments")
    public ResponseEntity<ShipmentResponse> registerShipment(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId,
            @Valid @RequestBody ShipmentRegisterRequest request
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(shipmentService.registerShipment(tradeId, memberId, request));
    }

    @Operation(summary = "배송 조회")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @SecurityRequirement(name = SwaggerConfig.MEMBER_UUID_SCHEME)
    @SecurityRequirement(name = SwaggerConfig.INTERNAL_TOKEN_SCHEME)
    @GetMapping("/{tradeId}/shipments")
    public ResponseEntity<ShipmentResponse> getShipment(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(shipmentService.getShipmentByTradeId(tradeId, memberId));
    }
}
