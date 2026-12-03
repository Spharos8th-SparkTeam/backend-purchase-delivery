package com.spark.backend_purchase_delivery.trade.controller;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.dto.response.CancelReasonResponse;
import com.spark.backend_purchase_delivery.trade.service.CancelReasonService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "CancelReason", description = "거래 취소 사유 API")
@RestController
@RequestMapping("/api/v1/cancel-reasons")
@RequiredArgsConstructor
public class CancelReasonController {

    private final CancelReasonService cancelReasonService;

    @Operation(summary = "취소 사유 목록 조회")
    @GetMapping
    public ResponseEntity<List<CancelReasonResponse>> getCancelReasons(
            @RequestHeader("X-Member-UUID") UUID memberId
    ) {
        if (memberId == null) {
            throw new BusinessException(ErrorCode.MISSING_MEMBER_UUID);
        }
        return ResponseEntity.ok(cancelReasonService.getCancelReasons());
    }
}
