package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.trade.dto.response.CancelReasonResponse;
import com.spark.backend_purchase_delivery.trade.entity.CancelReason;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CancelReasonServiceTest {

    @Mock
    private CancelReasonRepository cancelReasonRepository;

    @InjectMocks
    private CancelReasonService cancelReasonService;

    @Test
    void returnsReasonsInRepositoryOrder() throws Exception {
        when(cancelReasonRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of(
                reason("CHANGED_MIND", "단순 변심", 10),
                reason("OTHER", "기타", 50)
        ));

        List<CancelReasonResponse> responses = cancelReasonService.getCancelReasons();

        assertThat(responses).extracting(CancelReasonResponse::getReasonCode)
                .containsExactly("CHANGED_MIND", "OTHER");
        assertThat(responses.get(0).getLabel()).isEqualTo("단순 변심");
        assertThat(responses.get(0).getSortOrder()).isEqualTo(10);
    }

    @Test
    void returnsEmptyListWhenNoReasons() {
        when(cancelReasonRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of());

        assertThat(cancelReasonService.getCancelReasons()).isEmpty();
    }

    private CancelReason reason(String code, String label, int sortOrder) throws Exception {
        Constructor<CancelReason> constructor = CancelReason.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        CancelReason reason = constructor.newInstance();
        set(reason, "reasonCode", code);
        set(reason, "label", label);
        set(reason, "sortOrder", sortOrder);
        return reason;
    }

    private void set(CancelReason reason, String name, Object value) throws Exception {
        Field field = CancelReason.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(reason, value);
    }
}
