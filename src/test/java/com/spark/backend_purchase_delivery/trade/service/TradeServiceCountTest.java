package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.common.client.ChatClient;
import com.spark.backend_purchase_delivery.common.client.PaymentClient;
import com.spark.backend_purchase_delivery.common.client.ProductClient;
import com.spark.backend_purchase_delivery.common.client.UserClient;
import com.spark.backend_purchase_delivery.shipment.repository.ShipmentRepository;
import com.spark.backend_purchase_delivery.trade.dto.response.TradeCountResponse;
import com.spark.backend_purchase_delivery.trade.enums.TradePhase;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeMessageOutboxRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeRepository;
import com.spark.backend_purchase_delivery.trade.repository.TradeStatusLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradeServiceCountTest {

    private static final Set<TradePhase> LIST_VISIBLE_PHASES = EnumSet.of(
            TradePhase.PAID,
            TradePhase.SHIPPING,
            TradePhase.DELIVERED,
            TradePhase.CONFIRMED,
            TradePhase.CANCEL_REQUESTED,
            TradePhase.CANCELED
    );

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
    private PaymentClient paymentClient;

    @Mock
    private TradeMessageOutboxRepository tradeMessageOutboxRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TradeService tradeService;

    @Test
    void returnsPurchaseAndSellCountsWithListVisibleFilter() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(tradeRepository.countByBuyerUuidAndPhaseInAndPaidAtIsNotNull(memberId, LIST_VISIBLE_PHASES))
                .thenReturn(2L);
        when(tradeRepository.countBySellerUuidAndPhaseInAndPaidAtIsNotNull(memberId, LIST_VISIBLE_PHASES))
                .thenReturn(4L);

        TradeCountResponse response = tradeService.getTradeCounts(memberId);

        assertThat(response.getPurchaseCount()).isEqualTo(2L);
        assertThat(response.getSaleCount()).isEqualTo(4L);
        verify(tradeRepository).countByBuyerUuidAndPhaseInAndPaidAtIsNotNull(eq(memberId), eq(LIST_VISIBLE_PHASES));
        verify(tradeRepository).countBySellerUuidAndPhaseInAndPaidAtIsNotNull(eq(memberId), eq(LIST_VISIBLE_PHASES));
    }
}
