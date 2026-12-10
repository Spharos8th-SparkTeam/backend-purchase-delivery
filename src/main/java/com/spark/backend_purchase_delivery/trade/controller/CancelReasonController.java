package com.spark.backend_purchase_delivery.trade.controller;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import com.spark.backend_purchase_delivery.common.config.SwaggerConfig;
import com.spark.backend_purchase_delivery.trade.dto.response.CancelReasonResponse;
import com.spark.backend_purchase_delivery.trade.service.CancelReasonService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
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
    private final LoginMember loginMember;

    @Operation(summary = "취소 사유 목록 조회")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @SecurityRequirement(name = SwaggerConfig.MEMBER_UUID_SCHEME)
    @SecurityRequirement(name = SwaggerConfig.INTERNAL_TOKEN_SCHEME)
    @GetMapping
    public ResponseEntity<List<CancelReasonResponse>> getCancelReasons(
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(cancelReasonService.getCancelReasons());
    }
}
