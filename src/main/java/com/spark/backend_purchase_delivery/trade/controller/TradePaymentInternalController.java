package com.spark.backend_purchase_delivery.trade.controller;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import com.spark.backend_purchase_delivery.common.auth.ServiceTokenAuthenticator;
import com.spark.backend_purchase_delivery.common.config.SwaggerConfig;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentBindRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentSucceededRequest;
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

@Tag(name = "Trade Payment Internal", description = "결제 서비스 → 구매 거래 결제 결과 연동 API")
@RestController
@RequestMapping("/api/v1/internal/orders")
@RequiredArgsConstructor
public class TradePaymentInternalController {

    private final TradeService tradeService;
    private final LoginMember loginMember;
    private final ServiceTokenAuthenticator serviceTokenAuthenticator;

    @Operation(
            summary = "결제 요청 바인딩",
            description = "Checkout 생성 후 거래에 paymentUuid를 연결한다. 결제 전 취소 시 Session expire에 사용한다. X-Service-Token 필수."
    )
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping("/{tradeId}/payment-bound")
    public ResponseEntity<TradePaymentApplyResponse> bindPayment(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId,
            @RequestHeader(ServiceTokenAuthenticator.SERVICE_TOKEN_HEADER) String serviceToken,
            @Valid @RequestBody TradePaymentBindRequest request
    ) {
        serviceTokenAuthenticator.requireValid(serviceToken);
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.bindPayment(tradeId, memberId, request));
    }

    @Operation(
            summary = "결제 성공 반영",
            description = "결제 승인 결과를 거래 PAID로 반영한다. 거래가 이미 CANCELED면 applied=false로 건너뛴다. X-Service-Token 필수."
    )
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping("/{tradeId}/payment-succeeded")
    public ResponseEntity<TradePaymentApplyResponse> applyPaymentSucceeded(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId,
            @RequestHeader(ServiceTokenAuthenticator.SERVICE_TOKEN_HEADER) String serviceToken,
            @Valid @RequestBody TradePaymentSucceededRequest request
    ) {
        serviceTokenAuthenticator.requireValid(serviceToken);
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.applyPaymentSucceeded(tradeId, memberId, request));
    }
}
