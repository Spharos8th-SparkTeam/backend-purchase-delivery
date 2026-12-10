package com.spark.backend_purchase_delivery.shipment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ShipmentRegisterRequest {

    @NotBlank
    @Size(max = 50)
    private String courierName;

    @NotBlank
    @Size(max = 64)
    private String trackingNumber;
}
