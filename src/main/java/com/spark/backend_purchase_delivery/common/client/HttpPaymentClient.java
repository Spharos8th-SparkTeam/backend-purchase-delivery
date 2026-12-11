package com.spark.backend_purchase_delivery.common.client;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component
public class HttpPaymentClient implements PaymentClient {

    private static final Duration API_TIMEOUT = Duration.ofMinutes(1);

    private final RestClient restClient;
    private final LoginMember loginMember;

    public HttpPaymentClient(
            RestClient restClient,
            LoginMember loginMember,
            @Value("${clients.payment-base-url}") String baseUrl
    ) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(API_TIMEOUT)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(API_TIMEOUT);
        this.restClient = restClient.mutate()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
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
                // 결제 없음/이미 없는 슬롯은 거래 취소만 진행
                .onStatus(status -> status.value() == HttpStatus.NOT_FOUND.value(), (request, response) -> {
                })
                .onStatus(status -> status.value() == HttpStatus.CONFLICT.value(), (request, response) -> {
                    throw new BusinessException(ErrorCode.TRADE_PAYMENT_ALREADY_COMPLETED);
                })
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.PAYMENT_UPSTREAM_FAILED);
                })
                .toBodilessEntity();
    }
}
