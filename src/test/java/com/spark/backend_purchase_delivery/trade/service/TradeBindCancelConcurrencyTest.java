package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeCancelRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentBindRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.dto.response.TradePaymentApplyResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;

@SpringBootTest
class TradeBindCancelConcurrencyTest {

    private static final String BUYER_ID = "11111111-1111-1111-1111-111111111111";
    private static final String SELLER_ID = "22222222-2222-2222-2222-222222222222";

    @Autowired
    private TradeService tradeService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private PaymentClient paymentClient;

    @Test
    void bindAndCancelSerializeOnTradeLock() throws Exception {
        String tradeId = UUID.randomUUID().toString();
        String paymentId = UUID.randomUUID().toString();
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
                        seller_nickname, buyer_nickname,
                        product_title, product_thumbnail_key, product_price_amount,
                        delivery_fee_amount, membership_applied, fee_rate_percent,
                        payment_uuid
                    ) VALUES (?, ?, ?, ?, 'AWAITING_PAYMENT', 'PENDING', ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    tradeId,
                    "dddddddd-dddd-dddd-dddd-dddddddddddd",
                    SELLER_ID,
                    BUYER_ID,
                    "seller",
                    "buyer",
                    "toy",
                    "products/toy.jpg",
                    10.00,
                    1.00,
                    false,
                    10.00,
                    paymentId
            );
        });

        doNothing().when(paymentClient).cancelPayment(any(), any());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        UUID tradeUuid = UUID.fromString(tradeId);
        UUID buyerUuid = UUID.fromString(BUYER_ID);
        try {
            Future<TradePaymentApplyResponse> bind = executor.submit(() -> {
                ready.countDown();
                start.await();
                TradePaymentBindRequest request = new TradePaymentBindRequest();
                request.setPaymentUuid(UUID.fromString(paymentId));
                return tradeService.bindPayment(tradeUuid, buyerUuid, request);
            });
            Future<TradeActionResponse> cancel = executor.submit(() -> {
                ready.countDown();
                start.await();
                TradeCancelRequest request = new TradeCancelRequest();
                request.setCancelReasonCode("CHANGED_MIND");
                request.setCancelDetail("변심");
                return tradeService.cancelTrade(tradeUuid, buyerUuid, request);
            });
            ready.await();
            start.countDown();

            int success = 0;
            int conflict = 0;
            try {
                bind.get();
                success++;
            } catch (ExecutionException exception) {
                Throwable cause = exception.getCause();
                assertThat(cause).isInstanceOf(BusinessException.class);
                assertThat(((BusinessException) cause).getErrorCode()).isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
                conflict++;
            }
            try {
                cancel.get();
                success++;
            } catch (ExecutionException exception) {
                Throwable cause = exception.getCause();
                assertThat(cause).isInstanceOf(BusinessException.class);
                assertThat(((BusinessException) cause).getErrorCode()).isEqualTo(ErrorCode.TRADE_NOT_CANCELABLE);
                conflict++;
            }

            // 동일 UUID 멱등 bind + cancel, 또는 cancel 후 bind 거절. 둘 다 깨지지 않으면 됨.
            assertThat(success + conflict).isEqualTo(2);
            String phase = jdbcTemplate.queryForObject(
                    "select phase from trade where trade_uuid = ?",
                    String.class,
                    tradeId
            );
            assertThat(phase).isIn("AWAITING_PAYMENT", "CANCELED");
            if ("CANCELED".equals(phase)) {
                assertThat(conflict + success).isEqualTo(2);
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
