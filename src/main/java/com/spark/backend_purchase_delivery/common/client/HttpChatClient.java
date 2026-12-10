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
public class HttpChatClient implements ChatClient {

    private final RestClient restClient;
    private final LoginMember loginMember;

    public HttpChatClient(
            RestClient restClient,
            LoginMember loginMember,
            @Value("${clients.chat-base-url}") String baseUrl
    ) {
        this.restClient = restClient.mutate().baseUrl(baseUrl).build();
        this.loginMember = loginMember;
    }

    @Override
    public ChatRoomSnapshot getRoom(UUID chatRoomId) {
        Room body = restClient.get()
                .uri("/api/v1/chats/{chatRoomId}", chatRoomId)
                .headers(RequestIdentityHeaders::copy)
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.FORBIDDEN.value()
                        || status.value() == HttpStatus.NOT_FOUND.value(), (request, response) -> {
                    throw new BusinessException(ErrorCode.CHAT_ROOM_MISMATCH);
                })
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .body(Room.class);
        if (body == null || body.productId() == null || body.sellerId() == null || body.buyerId() == null) {
            throw new BusinessException(ErrorCode.CHAT_ROOM_MISMATCH);
        }
        return new ChatRoomSnapshot(chatRoomId, body.productId(), body.sellerId(), body.buyerId());
    }

    @Override
    public void notifySystemMessage(
            UUID chatRoomId,
            UUID tradeId,
            String systemCode,
            String content,
            UUID actorId
    ) {
        restClient.post()
                .uri("/api/v1/chats/{chatRoomId}/system-messages", chatRoomId)
                .headers(headers -> ChatRequestIdentity.apply(headers, actorId, loginMember))
                .body(new SystemMessage(systemCode, tradeId, content))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .toBodilessEntity();
    }

    private record SystemMessage(String systemCode, UUID purchaseId, String content) {
    }

    private record Room(UUID productId, UUID sellerId, UUID buyerId) {
    }
}
