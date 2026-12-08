package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public interface ChatClient {

    ChatRoomSnapshot getRoom(UUID chatRoomId);

    void notifySystemMessage(
            UUID chatRoomId,
            UUID tradeId,
            String systemCode,
            String content,
            UUID actorId
    );
}
