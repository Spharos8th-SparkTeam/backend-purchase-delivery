package com.spark.backend_purchase_delivery.common.client;

import com.spark.backend_purchase_delivery.common.error.BusinessException;
import com.spark.backend_purchase_delivery.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Component
public class HttpProductClient implements ProductClient {

    private final RestClient restClient;

    public HttpProductClient(
            RestClient restClient,
            @Value("${clients.product-base-url}") String baseUrl
    ) {
        this.restClient = restClient.mutate().baseUrl(baseUrl).build();
    }

    @Override
    public ProductSnapshot getProduct(UUID productId) {
        ProductDetail body = restClient.get()
                .uri("/api/v1/products/{productId}", productId)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
                })
                .body(ProductDetail.class);
        if (body == null || body.productUuid() == null || body.sellerUuid() == null || body.price() == null) {
            throw new BusinessException(ErrorCode.UPSTREAM_FAILED);
        }
        return new ProductSnapshot(
                body.productUuid(),
                body.title(),
                body.price(),
                body.sellerUuid(),
                body.status(),
                thumbnail(body.medias())
        );
    }

    private String thumbnail(List<ProductMedia> medias) {
        if (medias == null) {
            return null;
        }
        return medias.stream()
                .filter(media -> media.fileName() != null && !media.fileName().isBlank())
                .min(Comparator.comparingInt(media -> media.sortOrder() == null ? Integer.MAX_VALUE : media.sortOrder()))
                .map(ProductMedia::fileName)
                .orElse(null);
    }

    private record ProductDetail(
            UUID productUuid,
            String title,
            BigDecimal price,
            String status,
            UUID sellerUuid,
            List<ProductMedia> medias
    ) {
    }

    private record ProductMedia(String fileName, Integer sortOrder) {
    }
}
