package com.spark.backend_purchase_delivery.common.client;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class HttpUserClient implements UserClient {

    private final RestClient restClient;
    private final String serviceApiToken;

    public HttpUserClient(
            RestClient restClient,
            @Value("${clients.user-base-url}") String baseUrl,
            @Value("${clients.service-api-token:}") String serviceApiToken
    ) {
        this.restClient = restClient.mutate().baseUrl(baseUrl).build();
        this.serviceApiToken = serviceApiToken;
    }

    @Override
    public MemberSnapshot getUser(UUID userId) {
        UserProfile body = restClient.get()
                .uri("/api/v1/users/{userId}", userId)
                .headers(RequestIdentityHeaders::copy)
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.FORBIDDEN.value()
                        || status.value() == HttpStatus.UNAUTHORIZED.value(), (request, response) -> {
                    throw new BusinessException(ErrorCode.PROFILE_NOT_AVAILABLE);
                })
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .body(UserProfile.class);
        if (body == null || body.nickname() == null || body.nickname().isBlank()
                || body.email() == null || body.email().isBlank()) {
            throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
        }
        return new MemberSnapshot(userId, body.nickname(), body.email());
    }

    @Override
    public MemberSnapshot getMemberSnapshot(UUID userId) {
        if (serviceApiToken == null || serviceApiToken.isBlank()) {
            throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
        }
        UserProfile body = restClient.get()
                .uri("/api/v1/internal/users/{userId}/snapshot", userId)
                .header("X-Service-Token", serviceApiToken)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .body(UserProfile.class);
        if (body == null || body.nickname() == null || body.nickname().isBlank()
                || body.email() == null || body.email().isBlank()) {
            throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
        }
        return new MemberSnapshot(userId, body.nickname(), body.email());
    }

    private record UserProfile(UUID userId, String nickname, String email) {
    }
}
