package com.spark.backend_purchase_delivery.common.client;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

final class ChatRequestIdentity {

    private ChatRequestIdentity() {
    }

    static void apply(HttpHeaders headers, UUID actorId, LoginMember loginMember) {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            copyHeader(headers, request, HttpHeaders.AUTHORIZATION);
            copyHeader(headers, request, LoginMember.MEMBER_UUID_HEADER);
            copyHeader(headers, request, LoginMember.INTERNAL_TOKEN_HEADER);
        }
        if (headers.getFirst(LoginMember.MEMBER_UUID_HEADER) != null
                && headers.getFirst(LoginMember.INTERNAL_TOKEN_HEADER) != null) {
            return;
        }
        headers.set(LoginMember.MEMBER_UUID_HEADER, actorId.toString());
        headers.set(LoginMember.INTERNAL_TOKEN_HEADER, loginMember.issueInternalToken(actorId));
    }

    private static void copyHeader(HttpHeaders headers, HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        if (value != null && !value.isBlank()) {
            headers.set(name, value);
        }
    }
}
