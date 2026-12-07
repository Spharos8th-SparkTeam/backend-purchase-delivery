package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeCancelRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class TradeStateTransitionConcurrencyTest {

    private static final String BUYER_ID = "11111111-1111-1111-1111-111111111111";
    private static final String SELLER_ID = "22222222-2222-2222-2222-222222222222";

    @Autowired
    private TradeService tradeService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void onlyOneConcurrentTransitionSucceeds() throws Exception {
        String tradeId = UUID.randomUUID().toString();
        transactionTemplate.executeWithoutResult(status -> {
            Integer reasons = jdbcTemplate.queryForObject(
                    "select count(*) from cancel_reason where reason_code = ?",
                    Integer.class,
                    "CHANGED_MIND"
            );
            if (reasons == null || reasons == 0) {
                jdbcTemplate.update(
                        "INSERT INTO cancel_reason (reason_code, label, sort_order) VALUES (?, ?, ?)",
                        "CHANGED_MIND", "단순 변심", 10
                );
            }
            jdbcTemplate.update("""
                    INSERT INTO trade (
                        trade_uuid, product_uuid, seller_uuid, buyer_uuid,
                        phase, payment_status,
                        seller_nickname, buyer_nickname, seller_email, buyer_email,
                        product_title, product_thumbnail_key, product_price_amount,
                        delivery_fee_amount, membership_applied, fee_rate_percent
                    ) VALUES (?, ?, ?, ?, 'DELIVERED', 'PAID', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    tradeId,
                    "dddddddd-dddd-dddd-dddd-dddddddddddd",
                    SELLER_ID,
                    BUYER_ID,
                    "seller",
                    "buyer",
                    "seller@example.com",
                    "buyer@example.com",
                    "toy",
                    "products/toy.jpg",
                    10.00,
                    1.00,
                    false,
                    10.00
            );
        });

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<TradeActionResponse> confirm = executor.submit(() -> {
                ready.countDown();
                start.await();
                return tradeService.confirmTrade(UUID.fromString(tradeId), UUID.fromString(BUYER_ID));
            });
            Future<TradeActionResponse> cancel = executor.submit(() -> {
                ready.countDown();
                start.await();
                TradeCancelRequest request = new TradeCancelRequest();
                request.setCancelReasonCode("CHANGED_MIND");
                request.setCancelDetail("파손");
                return tradeService.cancelTrade(UUID.fromString(tradeId), UUID.fromString(SELLER_ID), request);
            });
            ready.await();
            start.countDown();

            int success = 0;
            int conflict = 0;
            for (Future<TradeActionResponse> future : java.util.List.of(confirm, cancel)) {
                try {
                    future.get();
                    success++;
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    assertThat(cause).isInstanceOf(BusinessException.class);
                    ErrorCode code = ((BusinessException) cause).getErrorCode();
                    assertThat(code).isIn(ErrorCode.TRADE_NOT_CONFIRMABLE, ErrorCode.TRADE_NOT_CANCELABLE);
                    conflict++;
                }
            }

            assertThat(success).isEqualTo(1);
            assertThat(conflict).isEqualTo(1);
            Integer logs = jdbcTemplate.queryForObject(
                    "select count(*) from trade_status_log where trade_uuid = ?",
                    Integer.class,
                    tradeId
            );
            assertThat(logs).isEqualTo(1);
        } finally {
            executor.shutdownNow();
            jdbcTemplate.update("delete from trade_status_log where trade_uuid = ?", tradeId);
            jdbcTemplate.update("delete from trade where trade_uuid = ?", tradeId);
        }
    }
}
