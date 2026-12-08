package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;

import java.util.UUID;

public record QueuedTradeMessage(UUID tradeId, TradeMessageCode systemCode) {
}
