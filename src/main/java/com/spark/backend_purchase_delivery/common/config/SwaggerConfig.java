package com.spark.backend_purchase_delivery.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("backend-purchase-delivery")
                        .version("v1"))
                .servers(List.of(
                        new Server()
                                .url("/")
                                .description("API Gateway")));
    }
}
