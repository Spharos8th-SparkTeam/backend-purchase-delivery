package com.spark.backend_purchase_delivery.trade.controller;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import com.spark.backend_purchase_delivery.common.config.SwaggerConfig;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentBindRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradePaymentApplyResponse;
import com.spark.backend_purchase_delivery.trade.service.TradeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Trade Payment Internal", description = "결제 서비스 → 구매 거래 결제 연동 API")
@RestController
@RequestMapping("/api/v1/internal/orders")
@RequiredArgsConstructor
public class TradePaymentInternalController {

    private final TradeService tradeService;
    private final LoginMember loginMember;

    @Operation(
            summary = "결제 요청 바인딩",
            description = "Checkout URL 반환 전 거래에 paymentUuid를 연결한다. 재결제 시 previousPaymentUuid로 현재 UUID를 검증한다."
    )
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping("/{tradeId}/payment-bound")
    public ResponseEntity<TradePaymentApplyResponse> bindPayment(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId,
            @Valid @RequestBody TradePaymentBindRequest request
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.bindPayment(tradeId, memberId, request));
    }
}