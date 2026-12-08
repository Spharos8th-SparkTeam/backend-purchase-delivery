package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.ChatRoomSnapshot;
import com.spark.backend_purchase_delivery.common.client.MemberSnapshot;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.ProductSnapshot;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import com.spark.backend_purchase_delivery.trade.dto.request.TradeRequest;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeActionResponse;
import com.spark.backend_purchase_delivery.trade.entity.Trade;
import com.spark.backend_purchase_delivery.trade.entity.TradeMessageOutbox;
import com.spark.backend_purchase_delivery.trade.enums.OutboxStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradeMessageCode;
import com.spark.backend_purchase_delivery.trade.enums.TradePaymentStatus;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServiceRequestTest {

    @Mock
    private TradeRepository tradeRepository;

    @Mock
    private TradeStatusLogRepository tradeStatusLogRepository;

    @Mock
    private CancelReasonRepository cancelReasonRepository;

    @Mock
    private ShipmentRepository shipmentRepository;

    @Mock
    private ProductClient productClient;

    @Mock
    private UserClient userClient;

    @Mock
    private ChatClient chatClient;

    @Mock
    private TradeMessageOutboxRepository tradeMessageOutboxRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TradeService tradeService;

    private final UUID buyerId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID sellerId = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private final UUID productId = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private final UUID chatRoomId = UUID.fromString("44444444-4444-4444-4444-444444444444");

    @Test
    void requestsTradeFromProductAndMember() {
        when(productClient.getProduct(productId)).thenReturn(product("ON_SALE"));
        when(chatClient.getRoom(chatRoomId)).thenReturn(room());
        when(userClient.getUser(buyerId)).thenReturn(new MemberSnapshot(buyerId, "buyer", "buyer@example.com"));
        when(userClient.getMemberSnapshot(sellerId)).thenReturn(new MemberSnapshot(sellerId, "seller", "seller@example.com"));

        TradeActionResponse response = tradeService.requestTrade(buyerId, request());

        ArgumentCaptor<Trade> saved = ArgumentCaptor.forClass(Trade.class);
        verify(tradeRepository).save(saved.capture());
        Trade trade = saved.getValue();
        assertThat(response.getPhase()).isEqualTo(TradePhase.REQUESTED);
        assertThat(response.getTradeId()).isEqualTo(trade.getTradeUuid());
        assertThat(trade.getPhase()).isEqualTo(TradePhase.REQUESTED);
        assertThat(trade.getPaymentStatus()).isEqualTo(TradePaymentStatus.PENDING);
        assertThat(trade.getSellerUuid()).isEqualTo(sellerId);
        assertThat(trade.getProductTitle()).isEqualTo("Bleach figure");
        assertThat(trade.getProductThumbnailKey()).isEqualTo("bleach.jpg");
        assertThat(trade.getDeliveryFeeAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(trade.getSellerNickname()).isEqualTo("seller");
        assertThat(trade.getBuyerEmail()).isEqualTo("buyer@example.com");
        assertThat(trade.getBuyerUuid()).isNotEqualTo(trade.getSellerUuid());
        verify(userClient, never()).getUser(sellerId);

        ArgumentCaptor<TradeMessageOutbox> outbox = ArgumentCaptor.forClass(TradeMessageOutbox.class);
        verify(tradeMessageOutboxRepository).save(outbox.capture());
        assertThat(outbox.getValue().getTradeUuid()).isEqualTo(trade.getTradeUuid());
        assertThat(outbox.getValue().getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(outbox.getValue().getSystemCode()).isEqualTo(TradeMessageCode.PURCHASE_REQUEST);
        assertThat(outbox.getValue().getContent()).isEqualTo(
                "Bleach figure · $42 구매를 신청합니다. 판매 승인을 부탁드려요."
        );
        verify(eventPublisher).publishEvent(
                new QueuedTradeMessage(trade.getTradeUuid(), TradeMessageCode.PURCHASE_REQUEST)
        );
        verify(chatClient, never()).notifySystemMessage(any(), any(), any(), any(), any());
    }

    @Test
    void rejectsRoomForAnotherProduct() {
        when(productClient.getProduct(productId)).thenReturn(product("ON_SALE"));
        when(chatClient.getRoom(chatRoomId)).thenReturn(new ChatRoomSnapshot(
                chatRoomId,
                UUID.fromString("99999999-9999-9999-9999-999999999999"),
                sellerId,
                buyerId
        ));

        assertThatThrownBy(() -> tradeService.requestTrade(buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CHAT_ROOM_MISMATCH);
        verify(tradeRepository, never()).save(any());
        verify(userClient, never()).getMemberSnapshot(any());
    }

    @Test
    void rejectsProductThatIsNotOnSale() {
        when(productClient.getProduct(productId)).thenReturn(product("RESERVED"));

        assertThatThrownBy(() -> tradeService.requestTrade(buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PRODUCT_NOT_ON_SALE);
        verify(tradeRepository, never()).save(any());
        verify(chatClient, never()).notifySystemMessage(any(), any(), any(), any(), any());
    }

    @Test
    void doesNotSaveWhenSellerProfileIsUnavailable() {
        when(productClient.getProduct(productId)).thenReturn(product("ON_SALE"));
        when(chatClient.getRoom(chatRoomId)).thenReturn(room());
        when(userClient.getUser(buyerId)).thenReturn(new MemberSnapshot(buyerId, "buyer", "buyer@example.com"));
        when(userClient.getMemberSnapshot(sellerId)).thenThrow(new BusinessException(ErrorCode.UPSTREAM_FAILED));

        assertThatThrownBy(() -> tradeService.requestTrade(buyerId, request()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UPSTREAM_FAILED);
        verify(tradeRepository, never()).save(any());
    }

    private TradeRequest request() {
        TradeRequest request = new TradeRequest();
        request.setProductId(productId);
        request.setChatRoomId(chatRoomId);
        return request;
    }

    private ChatRoomSnapshot room() {
        return new ChatRoomSnapshot(chatRoomId, productId, sellerId, buyerId);
    }

    private ProductSnapshot product(String status) {
        return new ProductSnapshot(
                productId,
                "Bleach figure",
                new BigDecimal("42.00"),
                sellerId,
                status,
                "bleach.jpg"
        );
    }
}
