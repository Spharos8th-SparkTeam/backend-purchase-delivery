package com.spark.backend_purchase_delivery.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class SwaggerConfig {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("backend-purchase-delivery")
                        .version("v1")
                        .description("인증이 필요한 API는 게이트웨이 스웨거 Authorize에 로그인 토큰만 넣는다. "
                                + "Bearer 글자는 붙이지 않는다."))
                .servers(List.of(
                        new Server()
                                .url("/")
                                .description("backend-purchase-delivery")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("게이트웨이 스웨거 Authorize에 로그인 토큰만 넣는다. "
                                        + "Bearer 글자는 붙이지 않는다.")));
    }
}
