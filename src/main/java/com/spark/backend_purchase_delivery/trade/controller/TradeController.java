package com.spark.backend_purchase_delivery.trade.controller;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import com.spark.backend_purchase_delivery.common.config.SwaggerConfig;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeAcceptRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeBuyerAddressRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeCancelRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeCountResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeDetailResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeSummaryResponse;
import com.spark.backend_purchase_delivery.trade.service.TradeService;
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

import java.util.List;
import java.util.UUID;

@Tag(name = "Trade", description = "구매/판매 거래 API")
@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class TradeController {

    private final TradeService tradeService;
    private final LoginMember loginMember;

    @Operation(summary = "구매 신청")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping
    public ResponseEntity<TradeActionResponse> requestTrade(
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId,
            @Valid @RequestBody TradeRequest request
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.requestTrade(memberId, request));
    }

    @Operation(summary = "구매 내역 목록 조회")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @GetMapping
    public ResponseEntity<List<TradeSummaryResponse>> getPurchaseTrades(
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.getPurchaseTrades(memberId));
    }

    @Operation(summary = "판매 내역 목록 조회")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @GetMapping("/sell")
    public ResponseEntity<List<TradeSummaryResponse>> getSellTrades(
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.getSellTrades(memberId));
    }

    @Operation(summary = "마이페이지 구매 판매 건수 조회")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @GetMapping("/counts")
    public ResponseEntity<TradeCountResponse> getTradeCounts(
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.getTradeCounts(memberId));
    }

    @Operation(summary = "거래 상세 조회")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @GetMapping("/{tradeId}")
    public ResponseEntity<TradeDetailResponse> getTradeDetail(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.getTradeDetail(tradeId, memberId));
    }

    @Operation(summary = "구매 수락")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping("/{tradeId}/accept")
    public ResponseEntity<TradeActionResponse> acceptTrade(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId,
            @Valid @RequestBody TradeAcceptRequest request
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.acceptTrade(tradeId, memberId, request));
    }

    @Operation(summary = "구매 거절")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping("/{tradeId}/reject")
    public ResponseEntity<TradeActionResponse> rejectTrade(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.rejectTrade(tradeId, memberId));
    }

    @Operation(
            summary = "구매자 배송지 저장",
            description = "결제 전 구매자가 선택한 주소록 배송지를 거래에 스냅샷으로 저장한다."
    )
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping("/{tradeId}/buyer-address")
    public ResponseEntity<TradeActionResponse> saveBuyerAddress(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId,
            @Valid @RequestBody TradeBuyerAddressRequest request
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.saveBuyerAddress(tradeId, memberId, request));
    }

    @Operation(summary = "구매 확정")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping("/{tradeId}/confirm")
    public ResponseEntity<TradeActionResponse> confirmTrade(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.confirmTrade(tradeId, memberId));
    }

    @Operation(summary = "거래 취소 요청")
    @SecurityRequirement(name = SwaggerConfig.BEARER_AUTH_SCHEME)
    @PostMapping("/{tradeId}/cancel")
    public ResponseEntity<TradeActionResponse> cancelTrade(
            @PathVariable UUID tradeId,
            @Parameter(hidden = true)
            @RequestHeader(LoginMember.MEMBER_UUID_HEADER) UUID memberId,
            @Valid @RequestBody TradeCancelRequest request
    ) {
        loginMember.requireMatching(memberId);
        return ResponseEntity.ok(tradeService.cancelTrade(tradeId, memberId, request));
    }

}
