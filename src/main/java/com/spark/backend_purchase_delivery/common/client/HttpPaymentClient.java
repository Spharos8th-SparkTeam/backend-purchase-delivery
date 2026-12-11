package com.spark.backend_purchase_delivery.common.client;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class HttpPaymentClient implements PaymentClient {

    private final RestClient restClient;
    private final LoginMember loginMember;

    public HttpPaymentClient(
            RestClient restClient,
            LoginMember loginMember,
            @Value("${clients.payment-base-url}") String baseUrl
    ) {
        this.restClient = restClient.mutate().baseUrl(baseUrl).build();
        this.loginMember = loginMember;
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
                    throw new BusinessException(ErrorCode.TRADE_PAYMENT_ALREADY_COMPLETED);
                })
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .toBodilessEntity();
    }
}
