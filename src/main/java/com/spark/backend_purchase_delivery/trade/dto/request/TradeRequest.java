package com.spark.backend_purchase_delivery.trade.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
public class TradeRequest {

    @NotNull
    private UUID productId;

    @NotNull
    private UUID chatRoomId;

    @NotBlank
    @Size(max = 30)
    private String buyerNickname;

    @NotBlank
    @Size(max = 30)
    private String sellerNickname;
}
