package com.spark.backend_purchase_delivery.trade.controller;

import com.spark.backend_purchase_delivery.common.client.SellerAddress;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TradeActionIntegrationTest {

    private static final String BUYER_ID = "11111111-1111-1111-1111-111111111111";
    private static final String SELLER_ID = "22222222-2222-2222-2222-222222222222";
    private static final String DELIVERED_TRADE_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    private static final String REQUESTED_TRADE_ID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";
    private static final String PAID_TRADE_ID = "cccccccc-cccc-cccc-cccc-cccccccccccc";
    private static final String DELIVERED_CANCEL_TRADE_ID = "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee";
    private static final String ADDRESS_ID = "33333333-3333-4333-8333-333333333333";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserClient userClient;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update(
                "INSERT INTO cancel_reason (reason_code, label, sort_order) VALUES (?, ?, ?)",
                "CHANGED_MIND", "단순 변심", 10
        );
        insertTrade(DELIVERED_TRADE_ID, "DELIVERED", "PAID");
        insertTrade(REQUESTED_TRADE_ID, "REQUESTED", "PENDING");
        insertTrade(PAID_TRADE_ID, "PAID", "PAID");
        insertTrade(DELIVERED_CANCEL_TRADE_ID, "DELIVERED", "PAID");
    }

    @Test
    void returnsMyPageTradeCounts() throws Exception {
        jdbcTemplate.update("UPDATE trade SET paid_at = CURRENT_TIMESTAMP(6) WHERE trade_uuid = ?", PAID_TRADE_ID);
        jdbcTemplate.update("UPDATE trade SET paid_at = CURRENT_TIMESTAMP(6) WHERE trade_uuid = ?", DELIVERED_TRADE_ID);
        insertTradeAsSeller("12121212-1212-1212-1212-121212121212", "CONFIRMED", "PAID");

        mockMvc.perform(get("/api/v1/orders/counts")
                        .header("X-Member-UUID", BUYER_ID)
                        .header("X-Internal-Token", token(BUYER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchaseCount").value(2))
                .andExpect(jsonPath("$.saleCount").value(1));
    }

    @Test
    void cancelReasonsConfirmAndCancel() throws Exception {
        mockMvc.perform(get("/api/v1/cancel-reasons")
                        .header("X-Member-UUID", BUYER_ID)
                        .header("X-Internal-Token", token(BUYER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reasonCode").value("CHANGED_MIND"))
                .andExpect(jsonPath("$[0].label").value("단순 변심"));

        mockMvc.perform(post("/api/v1/orders/" + DELIVERED_TRADE_ID + "/confirm")
                        .header("X-Member-UUID", BUYER_ID)
                        .header("X-Internal-Token", token(BUYER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("CONFIRMED"))
                .andExpect(jsonPath("$.message").value("구매가 확정되었습니다"));

        mockMvc.perform(post("/api/v1/orders/" + DELIVERED_TRADE_ID + "/cancel")
                        .header("X-Member-UUID", BUYER_ID)
                        .header("X-Internal-Token", token(BUYER_ID))
                        .contentType("application/json")
                        .content("{\"cancelReasonCode\":\"CHANGED_MIND\",\"cancelDetail\":\"변심\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(4901));

        mockMvc.perform(post("/api/v1/orders/" + REQUESTED_TRADE_ID + "/cancel")
                        .header("X-Member-UUID", BUYER_ID)
                        .header("X-Internal-Token", token(BUYER_ID))
                        .contentType("application/json")
                        .content("{\"cancelReasonCode\":\"CHANGED_MIND\",\"cancelDetail\":\"변심\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("CANCELED"))
                .andExpect(jsonPath("$.message").value("거래가 취소되었습니다"));

        mockMvc.perform(post("/api/v1/orders/" + PAID_TRADE_ID + "/cancel")
                        .header("X-Member-UUID", SELLER_ID)
                        .header("X-Internal-Token", token(SELLER_ID))
                        .contentType("application/json")
                        .content("{\"cancelReasonCode\":\"CHANGED_MIND\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("CANCEL_REQUESTED"));

        mockMvc.perform(post("/api/v1/orders/" + DELIVERED_CANCEL_TRADE_ID + "/cancel")
                        .header("X-Member-UUID", SELLER_ID)
                        .header("X-Internal-Token", token(SELLER_ID))
                        .contentType("application/json")
                        .content("{\"cancelReasonCode\":\"CHANGED_MIND\",\"cancelDetail\":\"파손\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("CANCEL_REQUESTED"))
                .andExpect(jsonPath("$.message").value("취소 요청이 접수되었습니다"));

        mockMvc.perform(post("/api/v1/orders/" + PAID_TRADE_ID + "/confirm")
                        .header("X-Member-UUID", SELLER_ID)
                        .header("X-Internal-Token", token(SELLER_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(4300));
    }

    @Test
    void sellerAcceptsAndRejectsRequestedTrade() throws Exception {
        String acceptTradeId = "ffffffff-ffff-ffff-ffff-ffffffffffff";
        String rejectTradeId = "99999999-9999-9999-9999-999999999999";
        insertTrade(acceptTradeId, "REQUESTED", "PENDING");
        insertTrade(rejectTradeId, "REQUESTED", "PENDING");
        insertPurchaseRequest(acceptTradeId);
        insertPurchaseRequest(rejectTradeId);
        when(userClient.getSellerAddress(UUID.fromString(SELLER_ID), UUID.fromString(ADDRESS_ID)))
                .thenReturn(new SellerAddress(
                        UUID.fromString(ADDRESS_ID),
                        "킴스파크",
                        "01098765432",
                        "서울 성동구 연무장길 18",
                        "1층",
                        "서울",
                        "성동구",
                        "KR",
                        "04799"
                ));

        mockMvc.perform(post("/api/v1/orders/" + acceptTradeId + "/accept")
                        .header("X-Member-UUID", BUYER_ID)
                        .header("X-Internal-Token", token(BUYER_ID))
                        .contentType("application/json")
                        .content(acceptBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(4300));

        mockMvc.perform(post("/api/v1/orders/" + acceptTradeId + "/accept")
                        .header("X-Member-UUID", SELLER_ID)
                        .header("X-Internal-Token", token(SELLER_ID))
                        .contentType("application/json")
                        .content(acceptBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("AWAITING_PAYMENT"))
                .andExpect(jsonPath("$.message").value("구매를 수락했습니다"))
                .andExpect(jsonPath("$.productPriceAmount").value(96.00))
                .andExpect(jsonPath("$.feeRatePercent").value(10.00))
                .andExpect(jsonPath("$.feeAmount").value(9.60))
                .andExpect(jsonPath("$.netAmount").value(86.40));

        entityManager.flush();
        String recipient = jdbcTemplate.queryForObject(
                "SELECT seller_recipient_name FROM trade WHERE trade_uuid = ?",
                String.class,
                acceptTradeId
        );
        assertThat(recipient).isEqualTo("킴스파크");

        mockMvc.perform(post("/api/v1/orders/" + acceptTradeId + "/accept")
                        .header("X-Member-UUID", SELLER_ID)
                        .header("X-Internal-Token", token(SELLER_ID))
                        .contentType("application/json")
                        .content(acceptBody()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(4904));

        mockMvc.perform(post("/api/v1/orders/" + PAID_TRADE_ID + "/reject")
                        .header("X-Member-UUID", SELLER_ID)
                        .header("X-Internal-Token", token(SELLER_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(4906));

        mockMvc.perform(post("/api/v1/orders/" + rejectTradeId + "/reject")
                        .header("X-Member-UUID", BUYER_ID)
                        .header("X-Internal-Token", token(BUYER_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(4300));

        mockMvc.perform(post("/api/v1/orders/" + rejectTradeId + "/reject")
                        .header("X-Member-UUID", SELLER_ID)
                        .header("X-Internal-Token", token(SELLER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("CANCELED"))
                .andExpect(jsonPath("$.message").value("구매 신청을 거절했습니다"));
    }

    private static String acceptBody() {
        return "{\"addressId\":\"" + ADDRESS_ID + "\"}";
    }

    private void insertPurchaseRequest(String tradeId) {
        jdbcTemplate.update("""
                INSERT INTO trade_message_outbox (
                    trade_uuid, chat_room_uuid, system_code, content, status, actor_member_uuid
                ) VALUES (?, ?, ?, ?, ?, ?)
                """,
                tradeId,
                "44444444-4444-4444-4444-444444444444",
                "PURCHASE_REQUEST",
                "신청",
                "SENT",
                BUYER_ID
        );
    }

    private static String token(String memberId) {
        SecretKey key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(
                "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA="
        ));
        return Jwts.builder()
                .subject(memberId)
                .expiration(Date.from(Instant.now().plus(1, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    private void insertTrade(String tradeId, String phase, String paymentStatus) {
        insertTrade(tradeId, phase, paymentStatus, SELLER_ID, BUYER_ID);
    }

    private void insertTradeAsSeller(String tradeId, String phase, String paymentStatus) {
        insertTrade(tradeId, phase, paymentStatus, BUYER_ID, SELLER_ID);
        jdbcTemplate.update("UPDATE trade SET paid_at = CURRENT_TIMESTAMP(6) WHERE trade_uuid = ?", tradeId);
    }

    private void insertTrade(
            String tradeId,
            String phase,
            String paymentStatus,
            String sellerId,
            String buyerId
    ) {
        jdbcTemplate.update("""
                INSERT INTO trade (
                    trade_uuid, product_uuid, seller_uuid, buyer_uuid,
                    phase, payment_status,
                    seller_nickname, buyer_nickname,
                    product_title, product_thumbnail_key, product_price_amount,
                    delivery_fee_amount, membership_applied, fee_rate_percent
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                tradeId,
                "dddddddd-dddd-dddd-dddd-dddddddddddd",
                sellerId,
                buyerId,
                phase,
                paymentStatus,
                "seller",
                "buyer",
                "toy",
                "products/toy.jpg",
                96.00,
                0.00,
                false,
                10.00
        );
    }
}
