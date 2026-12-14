package com.spark.backend_purchase_delivery.trade.entity;

import com.spark.backend_purchase_delivery.common.entity.BaseEntity;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Entity
@Table(name = "trade")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trade extends BaseEntity {

    private static final BigDecimal FEE_RATE_PERCENT = new BigDecimal("10.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "trade_uuid", length = 36, nullable = false, unique = true)
    private UUID tradeUuid;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "product_uuid", length = 36, nullable = false)
    private UUID productUuid;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "seller_uuid", length = 36, nullable = false)
    private UUID sellerUuid;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "buyer_uuid", length = 36, nullable = false)
    private UUID buyerUuid;

    @Enumerated(EnumType.STRING)
    @Column(name = "phase", length = 32, nullable = false)
    private TradePhase phase;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", length = 32, nullable = false)
    private TradePaymentStatus paymentStatus;

    @Column(name = "seller_nickname", length = 30, nullable = false)
    private String sellerNickname;

    @Column(name = "buyer_nickname", length = 30, nullable = false)
    private String buyerNickname;

    @Column(name = "product_title", length = 100, nullable = false)
    private String productTitle;

    @Column(name = "product_thumbnail_key", length = 255, nullable = false)
    private String productThumbnailKey;

    @Column(name = "product_price_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal productPriceAmount;

    @Column(name = "delivery_fee_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal deliveryFeeAmount;

    @Column(name = "membership_applied", nullable = false)
    private boolean membershipApplied;

    @ColumnDefault("10.00")
    @Column(name = "fee_rate_percent", precision = 5, scale = 2, nullable = false)
    private BigDecimal feeRatePercent;

    @Column(name = "buyer_recipient_name", length = 100)
    private String buyerRecipientName;

    @Column(name = "buyer_phone_number", length = 30)
    private String buyerPhoneNumber;

    @Column(name = "buyer_address_line", length = 255)
    private String buyerAddressLine;

    @Column(name = "buyer_address_detail", length = 150)
    private String buyerAddressDetail;

    @Column(name = "buyer_city", length = 100)
    private String buyerCity;

    @Column(name = "buyer_admin_area", length = 100)
    private String buyerAdminArea;

    @Column(name = "buyer_country", length = 40)
    private String buyerCountry;

    @Column(name = "buyer_postcode", length = 20)
    private String buyerPostcode;

    @Column(name = "customs_clearance_code", length = 30)
    private String customsClearanceCode;

    @Column(name = "seller_recipient_name", length = 100)
    private String sellerRecipientName;

    @Column(name = "seller_phone_number", length = 30)
    private String sellerPhoneNumber;

    @Column(name = "seller_address_line", length = 255)
    private String sellerAddressLine;

    @Column(name = "seller_address_detail", length = 150)
    private String sellerAddressDetail;

    @Column(name = "seller_city", length = 100)
    private String sellerCity;

    @Column(name = "seller_admin_area", length = 100)
    private String sellerAdminArea;

    @Column(name = "seller_country", length = 40)
    private String sellerCountry;

    @Column(name = "seller_postcode", length = 20)
    private String sellerPostcode;

    // 이 거래에 고른 정산 계좌. 판매자가 고르기 전에는 비어 있고, 번호는 암호문만 둔다.
    @Column(name = "payout_holder_name", length = 100)
    private String payoutHolderName;

    @Column(name = "payout_bank_name", length = 100)
    private String payoutBankName;

    @Column(name = "payout_bank_code", length = 20)
    private String payoutBankCode;

    @Column(name = "payout_account_cipher", length = 512)
    private String payoutAccountCipher;

    @Column(name = "payout_encryption_key_id", length = 64)
    private String payoutEncryptionKeyId;

    @Column(name = "cancel_reason_code", length = 40)
    private String cancelReasonCode;

    @Column(name = "cancel_detail", length = 500)
    private String cancelDetail;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "canceled_by_uuid", length = 36)
    private UUID canceledByUuid;

    @Column(name = "accept_due_at")
    private LocalDateTime acceptDueAt;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "payment_uuid", length = 36)
    private UUID paymentUuid;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(name = "confirm_due_at")
    private LocalDateTime confirmDueAt;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "cancel_requested_at")
    private LocalDateTime cancelRequestedAt;

    @Column(name = "canceled_at")
    private LocalDateTime canceledAt;

    public static Trade request(
            UUID buyerId,
            UUID sellerId,
            UUID productId,
            String productTitle,
            String productThumbnailKey,
            BigDecimal productPriceAmount,
            String buyerNickname,
            String sellerNickname
    ) {
        Trade trade = new Trade();
        trade.tradeUuid = UUID.randomUUID();
        trade.buyerUuid = buyerId;
        trade.sellerUuid = sellerId;
        trade.productUuid = productId;
        trade.phase = TradePhase.REQUESTED;
        trade.paymentStatus = TradePaymentStatus.PENDING;
        trade.productTitle = productTitle;
        trade.productThumbnailKey = productThumbnailKey;
        trade.productPriceAmount = productPriceAmount;
        trade.deliveryFeeAmount = BigDecimal.ZERO;
        trade.membershipApplied = false;
        trade.feeRatePercent = FEE_RATE_PERCENT;
        trade.buyerNickname = buyerNickname;
        trade.sellerNickname = sellerNickname;
        return trade;
    }

    public boolean isParticipant(UUID memberId) {
        return buyerUuid.equals(memberId) || sellerUuid.equals(memberId);
    }

    public boolean isBuyer(UUID memberId) {
        return buyerUuid.equals(memberId);
    }

    public void markAccepted(
            LocalDateTime acceptedAt,
            String recipientName,
            String phoneNumber,
            String addressLine,
            String addressDetail,
            String city,
            String adminArea,
            String country,
            String postcode
    ) {
        this.phase = TradePhase.AWAITING_PAYMENT;
        this.acceptedAt = acceptedAt;
        this.sellerRecipientName = recipientName;
        this.sellerPhoneNumber = phoneNumber;
        this.sellerAddressLine = addressLine;
        this.sellerAddressDetail = addressDetail;
        this.sellerCity = city;
        this.sellerAdminArea = adminArea;
        this.sellerCountry = country;
        this.sellerPostcode = postcode;
    }

    public void bindBuyerAddress(
            String recipientName,
            String phoneNumber,
            String addressLine,
            String addressDetail,
            String city,
            String adminArea,
            String country,
            String postcode
    ) {
        this.buyerRecipientName = recipientName;
        this.buyerPhoneNumber = phoneNumber;
        this.buyerAddressLine = addressLine;
        this.buyerAddressDetail = addressDetail;
        this.buyerCity = city;
        this.buyerAdminArea = adminArea;
        this.buyerCountry = country;
        this.buyerPostcode = postcode;
    }

    public boolean hasBuyerAddress() {
        return present(buyerRecipientName)
                && present(buyerPhoneNumber)
                && present(buyerAddressLine)
                && present(buyerCity)
                && present(buyerAdminArea)
                && present(buyerCountry)
                && present(buyerPostcode);
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    public void bindPayment(UUID paymentUuid) {
        this.paymentUuid = paymentUuid;
        this.paymentStatus = TradePaymentStatus.PENDING;
    }

    public void markPaymentFailed() {
        this.paymentStatus = TradePaymentStatus.FAILED;
    }

    public void markPaid(UUID paymentUuid, LocalDateTime paidAt) {
        if (this.paymentStatus == TradePaymentStatus.REFUNDED
                || this.paymentStatus == TradePaymentStatus.REFUND_PENDING) {
            return;
        }
        this.phase = TradePhase.PAID;
        this.paymentStatus = TradePaymentStatus.PAID;
        this.paymentUuid = paymentUuid;
        this.paidAt = paidAt;
    }

    public void markRefunded(UUID paymentUuid) {
        if (this.paymentUuid != null && !this.paymentUuid.equals(paymentUuid)) {
            return;
        }
        this.paymentStatus = TradePaymentStatus.REFUNDED;
        if (this.paymentUuid == null) {
            this.paymentUuid = paymentUuid;
        }
    }

    public void markShipped() {
        this.phase = TradePhase.SHIPPING;
    }

    public void markDelivered(LocalDateTime deliveredAt) {
        this.phase = TradePhase.DELIVERED;
        if (this.deliveredAt == null) {
            this.deliveredAt = deliveredAt;
        }
    }

    public void markConfirmed(LocalDateTime confirmedAt) {
        this.phase = TradePhase.CONFIRMED;
        this.confirmedAt = confirmedAt;
    }

    public void markCanceled(UUID memberId, String reasonCode, String detail, LocalDateTime canceledAt) {
        this.phase = TradePhase.CANCELED;
        this.paymentStatus = TradePaymentStatus.CANCELED;
        this.cancelReasonCode = reasonCode;
        this.cancelDetail = detail;
        this.canceledByUuid = memberId;
        this.canceledAt = canceledAt;
    }

    public void markCancelRequested(UUID memberId, String reasonCode, String detail, LocalDateTime requestedAt) {
        this.phase = TradePhase.CANCEL_REQUESTED;
        this.cancelReasonCode = reasonCode;
        this.cancelDetail = detail;
        this.canceledByUuid = memberId;
        this.cancelRequestedAt = requestedAt;
    }
}
