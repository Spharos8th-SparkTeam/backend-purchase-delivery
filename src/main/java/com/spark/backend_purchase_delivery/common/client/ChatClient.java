package com.spark.backend_purchase_delivery.common.client;

import java.util.UUID;

public interface ChatClient {

    ChatRoomSnapshot getRoom(UUID chatRoomId);

    void notifyPurchaseRequest(UUID chatRoomId, UUID tradeId, String content);
}
