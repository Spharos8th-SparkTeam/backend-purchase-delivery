package com.spark.backend_purchase_delivery.common.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Component
public class HttpPaymentClient implements PaymentClient {

    // 결제 서비스: 이미 완료/환불/실패 등으로 취소 불가 (INVALID_PAYMENT_STATE)
    private static final int PAYMENT_INVALID_STATE_CODE = 4900;
    private static final Set<Integer> PAYMENT_ALREADY_COMPLETED_CODES = Set.of(PAYMENT_INVALID_STATE_CODE);
    private static final Set<String> REBINDABLE_STATUSES = Set.of("FAILED", "CANCELED", "CANCELLED", "EXPIRED");

    private final RestClient restClient;
    private final LoginMember loginMember;
    private final ObjectMapper objectMapper;

    public HttpPaymentClient(
            RestClient restClient,
            LoginMember loginMember,
            ObjectMapper objectMapper,
            @Value("${clients.payment-base-url}") String baseUrl
    ) {
        this.restClient = restClient.mutate().baseUrl(baseUrl).build();
        this.loginMember = loginMember;
        this.objectMapper = objectMapper;
    }

    @Override
    public void cancelPayment(UUID paymentUuid, UUID buyerId) {
        restClient.post()
                .uri("/api/v1/payments/{paymentUuid}/cancel", paymentUuid)
                .headers(headers -> {
                    headers.set(LoginMember.MEMBER_UUID_HEADER, buyerId.toString());
                    headers.set(LoginMember.INTERNAL_TOKEN_HEADER, loginMember.issueInternalToken(buyerId));
                })
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.CONFLICT.value(), (request, response) -> {
                    Integer businessCode = readBusinessCode(response.getBody());
                    if (businessCode != null && PAYMENT_ALREADY_COMPLETED_CODES.contains(businessCode)) {
                        throw new BusinessException(ErrorCode.TRADE_PAYMENT_ALREADY_COMPLETED);
                    }
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .toBodilessEntity();
    }

    @Override
    public boolean isRebindable(UUID paymentUuid, UUID buyerId) {
        try {
            String body = restClient.get()
                    .uri("/api/v1/payments/{paymentUuid}", paymentUuid)
                    .headers(headers -> {
                        headers.set(LoginMember.MEMBER_UUID_HEADER, buyerId.toString());
                        headers.set(LoginMember.INTERNAL_TOKEN_HEADER, loginMember.issueInternalToken(buyerId));
                    })
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                    })
                    .body(String.class);
            String status = readPaymentStatus(body);
            return status != null && REBINDABLE_STATUSES.contains(status.toUpperCase(Locale.ROOT));
        } catch (BusinessException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
        }
    }

    private String readPaymentStatus(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode status = root.get("status");
            if (status == null || status.isNull()) {
                JsonNode data = root.get("data");
                if (data != null) {
                    status = data.get("status");
                }
            }
            return status != null && !status.isNull() ? status.asText() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private Integer readBusinessCode(InputStream body) {
        if (body == null) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode code = root.get("code");
            return code != null && code.isNumber() ? code.asInt() : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
