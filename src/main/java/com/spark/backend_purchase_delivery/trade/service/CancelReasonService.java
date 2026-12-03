package com.spark.backend_purchase_delivery.trade.service;

import com.spark.backend_purchase_delivery.trade.dto.response.CancelReasonResponse;
import com.spark.backend_purchase_delivery.trade.repository.CancelReasonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CancelReasonService {

    private final CancelReasonRepository cancelReasonRepository;

    public List<CancelReasonResponse> getCancelReasons() {
        return cancelReasonRepository.findAllByOrderBySortOrderAsc().stream()
                .map(reason -> CancelReasonResponse.builder()
                        .reasonCode(reason.getReasonCode())
                        .label(reason.getLabel())
                        .sortOrder(reason.getSortOrder())
                        .build())
                .toList();
    }
}
