package com.spark.backend_purchase_delivery.common.client;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

final class RequestIdentityHeaders {

    private RequestIdentityHeaders() {
    }

    static void copy(HttpHeaders headers) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return;
        }
        HttpServletRequest request = attributes.getRequest();
        copyHeader(headers, request, HttpHeaders.AUTHORIZATION);
        copyHeader(headers, request, "X-Member-UUID");
        copyHeader(headers, request, "X-Internal-Token");
    }

    private static void copyHeader(HttpHeaders headers, HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        if (value != null && !value.isBlank()) {
            headers.set(name, value);
        }
    }
}
