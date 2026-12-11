package com.spark.backend_purchase_delivery.common.auth;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

class ServiceTokenAuthenticatorTest {

    @Test
    void acceptsMatchingToken() {
        ServiceTokenAuthenticator authenticator = new ServiceTokenAuthenticator("secret-token");
        assertThatCode(() -> authenticator.requireValid("secret-token")).doesNotThrowAnyException();
    }

    @Test
    void rejectsBlankConfiguredToken() {
        ServiceTokenAuthenticator authenticator = new ServiceTokenAuthenticator(" ");
        assertThatThrownBy(() -> authenticator.requireValid("secret-token"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
    }

    @Test
    void rejectsMismatchedToken() {
        ServiceTokenAuthenticator authenticator = new ServiceTokenAuthenticator("secret-token");
        assertThatThrownBy(() -> authenticator.requireValid("other"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_AUTHORIZED_OTHER);
    }
}
