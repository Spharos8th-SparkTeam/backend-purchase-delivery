package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeCancelRequest;
import com.spark.backend_purchase_delivery.trade.dto.request.TradePaymentBindRequest;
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
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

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
    void cancelAfterBindCallsPaymentCancelOnceAndCancelsTrade() {
        String tradeId = insertAwaitingPaymentTrade(null);
        UUID tradeUuid = UUID.fromString(tradeId);
        UUID buyerUuid = UUID.fromString(BUYER_ID);
        UUID paymentUuid = UUID.randomUUID();
        ensureCancelReason();
        doNothing().when(paymentClient).cancelPayment(eq(paymentUuid), eq(buyerUuid));

        TradePaymentBindRequest bindRequest = new TradePaymentBindRequest();
        bindRequest.setPaymentUuid(paymentUuid);
        tradeService.bindPayment(tradeUuid, buyerUuid, bindRequest);

        TradeCancelRequest cancelRequest = new TradeCancelRequest();
        cancelRequest.setCancelReasonCode("CHANGED_MIND");
        cancelRequest.setCancelDetail("변심");
        tradeService.cancelTrade(tradeUuid, buyerUuid, cancelRequest);

        assertThat(phaseOf(tradeId)).isEqualTo("CANCELED");
        assertThat(paymentUuidOf(tradeId)).isEqualTo(paymentUuid.toString());
        verify(paymentClient, times(1)).cancelPayment(paymentUuid, buyerUuid);
    }

    @Test
    void bindAfterCancelIsRejectedAndPaymentCancelNotCalled() {
        String tradeId = insertAwaitingPaymentTrade(null);
        UUID tradeUuid = UUID.fromString(tradeId);
        UUID buyerUuid = UUID.fromString(BUYER_ID);
        ensureCancelReason();

        TradeCancelRequest cancelRequest = new TradeCancelRequest();
        cancelRequest.setCancelReasonCode("CHANGED_MIND");
        cancelRequest.setCancelDetail("변심");
        tradeService.cancelTrade(tradeUuid, buyerUuid, cancelRequest);

        TradePaymentBindRequest bindRequest = new TradePaymentBindRequest();
        bindRequest.setPaymentUuid(UUID.randomUUID());
        assertThatThrownBy(() -> tradeService.bindPayment(tradeUuid, buyerUuid, bindRequest))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);

        assertThat(phaseOf(tradeId)).isEqualTo("CANCELED");
        assertThat(paymentUuidOf(tradeId)).isNull();
        verify(paymentClient, never()).cancelPayment(any(), any());
    }

    @Test
    void keepsTradeAndUuidWhenPaymentCancelFailsAfterBind() {
        String tradeId = insertAwaitingPaymentTrade(null);
        UUID tradeUuid = UUID.fromString(tradeId);
        UUID buyerUuid = UUID.fromString(BUYER_ID);
        UUID paymentUuid = UUID.randomUUID();
        ensureCancelReason();
        doThrow(new BusinessException(ErrorCode.UPSTREAM_FAILED))
                .when(paymentClient)
                .cancelPayment(paymentUuid, buyerUuid);

        TradePaymentBindRequest bindRequest = new TradePaymentBindRequest();
        bindRequest.setPaymentUuid(paymentUuid);
        tradeService.bindPayment(tradeUuid, buyerUuid, bindRequest);

        TradeCancelRequest cancelRequest = new TradeCancelRequest();
        cancelRequest.setCancelReasonCode("CHANGED_MIND");
        cancelRequest.setCancelDetail("변심");
        assertThatThrownBy(() -> tradeService.cancelTrade(tradeUuid, buyerUuid, cancelRequest))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UPSTREAM_FAILED);

        assertThat(phaseOf(tradeId)).isEqualTo("AWAITING_PAYMENT");
        assertThat(paymentUuidOf(tradeId)).isEqualTo(paymentUuid.toString());
    }

    @Test
    void onlyOneConcurrentFirstBindSucceeds() throws Exception {
        String tradeId = insertAwaitingPaymentTrade(null);
        UUID tradeUuid = UUID.fromString(tradeId);
        UUID buyerUuid = UUID.fromString(BUYER_ID);
        UUID firstPayment = UUID.randomUUID();
        UUID secondPayment = UUID.randomUUID();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<TradePaymentApplyResponse> first = executor.submit(() -> {
                ready.countDown();
                start.await();
                TradePaymentBindRequest request = new TradePaymentBindRequest();
                request.setPaymentUuid(firstPayment);
                return tradeService.bindPayment(tradeUuid, buyerUuid, request);
            });
            Future<TradePaymentApplyResponse> second = executor.submit(() -> {
                ready.countDown();
                start.await();
                TradePaymentBindRequest request = new TradePaymentBindRequest();
                request.setPaymentUuid(secondPayment);
                return tradeService.bindPayment(tradeUuid, buyerUuid, request);
            });
            ready.await();
            start.countDown();

            int success = 0;
            int conflict = 0;
            AtomicReference<UUID> winner = new AtomicReference<>();
            for (Future<TradePaymentApplyResponse> future : java.util.List.of(first, second)) {
                try {
                    TradePaymentApplyResponse response = future.get();
                    assertThat(response.isApplied()).isTrue();
                    success++;
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    assertThat(cause).isInstanceOf(BusinessException.class);
                    assertThat(((BusinessException) cause).getErrorCode()).isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
                    conflict++;
                }
            }
            assertThat(success).isEqualTo(1);
            assertThat(conflict).isEqualTo(1);

            String bound = paymentUuidOf(tradeId);
            assertThat(bound).isIn(firstPayment.toString(), secondPayment.toString());
            winner.set(UUID.fromString(bound));
            assertThat(phaseOf(tradeId)).isEqualTo("AWAITING_PAYMENT");
            assertThat(winner.get()).isNotNull();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentBindAndCancelFromUnboundEndsCanceled() throws Exception {
        String tradeId = insertAwaitingPaymentTrade(null);
        UUID tradeUuid = UUID.fromString(tradeId);
        UUID buyerUuid = UUID.fromString(BUYER_ID);
        UUID paymentUuid = UUID.randomUUID();
        ensureCancelReason();
        doNothing().when(paymentClient).cancelPayment(any(), any());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> bind = executor.submit(() -> {
                ready.countDown();
                start.await();
                TradePaymentBindRequest request = new TradePaymentBindRequest();
                request.setPaymentUuid(paymentUuid);
                return tradeService.bindPayment(tradeUuid, buyerUuid, request);
            });
            Future<?> cancel = executor.submit(() -> {
                ready.countDown();
                start.await();
                TradeCancelRequest request = new TradeCancelRequest();
                request.setCancelReasonCode("CHANGED_MIND");
                request.setCancelDetail("변심");
                return tradeService.cancelTrade(tradeUuid, buyerUuid, request);
            });
            ready.await();
            start.countDown();

            boolean bindOk = false;
            boolean cancelOk = false;
            try {
                bind.get();
                bindOk = true;
            } catch (ExecutionException exception) {
                assertThat(exception.getCause()).isInstanceOf(BusinessException.class);
                assertThat(((BusinessException) exception.getCause()).getErrorCode())
                        .isEqualTo(ErrorCode.TRADE_NOT_PAYABLE);
            }
            try {
                cancel.get();
                cancelOk = true;
            } catch (ExecutionException exception) {
                assertThat(exception.getCause()).isInstanceOf(BusinessException.class);
                assertThat(((BusinessException) exception.getCause()).getErrorCode())
                        .isEqualTo(ErrorCode.TRADE_NOT_CANCELABLE);
            }

            assertThat(phaseOf(tradeId)).isEqualTo("CANCELED");
            assertThat(cancelOk).isTrue();
            if (bindOk) {
                assertThat(paymentUuidOf(tradeId)).isEqualTo(paymentUuid.toString());
                verify(paymentClient, times(1)).cancelPayment(paymentUuid, buyerUuid);
            } else {
                assertThat(paymentUuidOf(tradeId)).isNull();
                verify(paymentClient, never()).cancelPayment(any(), any());
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private void ensureCancelReason() {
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
        });
    }

    private String insertAwaitingPaymentTrade(String paymentUuid) {
        String tradeId = UUID.randomUUID().toString();
        transactionTemplate.executeWithoutResult(status -> {
            if (paymentUuid == null) {
                jdbcTemplate.update("""
                        INSERT INTO trade (
                            trade_uuid, product_uuid, seller_uuid, buyer_uuid,
                            phase, payment_status,
                            seller_nickname, buyer_nickname,
                            product_title, product_thumbnail_key, product_price_amount,
                            delivery_fee_amount, membership_applied, fee_rate_percent,
                            buyer_recipient_name, buyer_phone_number, buyer_address_line,
                            buyer_city, buyer_admin_area, buyer_country, buyer_postcode
                        ) VALUES (?, ?, ?, ?, 'AWAITING_PAYMENT', 'PENDING', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
                        "구매자",
                        "01012345678",
                        "서울 강남구 테헤란로 1",
                        "서울",
                        "강남구",
                        "KR",
                        "06236"
                );
            } else {
                jdbcTemplate.update("""
                        INSERT INTO trade (
                            trade_uuid, product_uuid, seller_uuid, buyer_uuid,
                            phase, payment_status,
                            seller_nickname, buyer_nickname,
                            product_title, product_thumbnail_key, product_price_amount,
                            delivery_fee_amount, membership_applied, fee_rate_percent,
                            payment_uuid,
                            buyer_recipient_name, buyer_phone_number, buyer_address_line,
                            buyer_city, buyer_admin_area, buyer_country, buyer_postcode
                        ) VALUES (?, ?, ?, ?, 'AWAITING_PAYMENT', 'PENDING', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
                        paymentUuid,
                        "구매자",
                        "01012345678",
                        "서울 강남구 테헤란로 1",
                        "서울",
                        "강남구",
                        "KR",
                        "06236"
                );
            }
        });
        return tradeId;
    }

    private String phaseOf(String tradeId) {
        return jdbcTemplate.queryForObject(
                "select phase from trade where trade_uuid = ?",
                String.class,
                tradeId
        );
    }

    private String paymentUuidOf(String tradeId) {
        return jdbcTemplate.queryForObject(
                "select payment_uuid from trade where trade_uuid = ?",
                String.class,
                tradeId
        );
    }
}
