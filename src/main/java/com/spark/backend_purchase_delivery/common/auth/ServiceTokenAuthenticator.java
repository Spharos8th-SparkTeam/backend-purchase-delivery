package com.spark.backend_purchase_delivery.common.auth;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ServiceTokenAuthenticator {

    public static final String SERVICE_TOKEN_HEADER = "X-Service-Token";

    private final String expectedToken;

    public ServiceTokenAuthenticator(@Value("${clients.service-api-token:}") String expectedToken) {
        this.expectedToken = expectedToken;
    }

    public void requireValid(String token) {
        if (expectedToken == null || expectedToken.isBlank()) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
        if (token == null || token.isBlank() || !expectedToken.equals(token)) {
            throw new BusinessException(ErrorCode.NOT_AUTHORIZED_OTHER);
        }
    }
}
