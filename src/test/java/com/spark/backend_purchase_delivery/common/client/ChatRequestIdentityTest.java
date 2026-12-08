package com.spark.backend_purchase_delivery.common.client;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ChatRequestIdentityTest {

    private static final UUID ACTOR_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void scheduledCallSignsTheStoredActor() {
        LoginMember loginMember = new LoginMember(new MockEnvironment());
        HttpHeaders headers = new HttpHeaders();

        ChatRequestIdentity.apply(headers, ACTOR_ID, loginMember);

        assertThat(headers.getFirst(LoginMember.MEMBER_UUID_HEADER)).isEqualTo(ACTOR_ID.toString());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(
                LoginMember.INTERNAL_TOKEN_HEADER,
                headers.getFirst(LoginMember.INTERNAL_TOKEN_HEADER)
        );
        request.addHeader(LoginMember.MEMBER_UUID_HEADER, ACTOR_ID.toString());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        assertThat(loginMember.requireMatching(ACTOR_ID)).isEqualTo(ACTOR_ID);
    }
}
