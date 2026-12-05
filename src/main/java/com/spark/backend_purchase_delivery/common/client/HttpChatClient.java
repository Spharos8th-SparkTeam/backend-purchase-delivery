package com.spark.backend_purchase_delivery.common.client;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class HttpChatClient implements ChatClient {

    private final RestClient restClient;

    public HttpChatClient(
            RestClient restClient,
            @Value("${clients.chat-base-url}") String baseUrl
    ) {
        this.restClient = restClient.mutate().baseUrl(baseUrl).build();
    }

    @Override
    public void notifyPurchaseRequest(UUID chatRoomId, UUID tradeId, String content) {
        restClient.post()
                .uri("/api/v1/chats/{chatRoomId}/system-messages", chatRoomId)
                .headers(RequestIdentityHeaders::copy)
                .body(new SystemMessage(SystemCode.PURCHASE_REQUEST.name(), tradeId, content))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .toBodilessEntity();
    }

    private record SystemMessage(String systemCode, UUID purchaseId, String content) {
    }

    private enum SystemCode {
        PURCHASE_REQUEST
    }
}
