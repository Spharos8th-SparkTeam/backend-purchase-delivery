package com.spark.backend_purchase_delivery.common.config;

import com.spark.backend_purchase_delivery.common.auth.LoginMember;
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

    public static final String MEMBER_UUID_SCHEME = "memberUuid";
    public static final String INTERNAL_TOKEN_SCHEME = "internalToken";
    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("backend-purchase-delivery")
                        .version("v1")
                        .description("Gateway Swagger는 우측 상단 Authorize에 로그인 액세스 토큰만 넣는다. "
                                + "Bearer 글자는 붙이지 않는다. "
                                + "로컬에서 서비스를 직접 호출할 때는 "
                                + LoginMember.MEMBER_UUID_HEADER + " 와 "
                                + LoginMember.INTERNAL_TOKEN_HEADER + " 를 Authorize에 설정한다."))
                .servers(List.of(
                        new Server()
                                .url("/")
                                .description("API Gateway")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("로그인 응답 Authorization의 Bearer 값. "
                                        + "Gateway Swagger Authorize에는 Bearer 없이 토큰만 넣는다."))
                        .addSecuritySchemes(MEMBER_UUID_SCHEME, new SecurityScheme()
                                .name(LoginMember.MEMBER_UUID_HEADER)
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .description("로그인 회원 UUID. "
                                        + LoginMember.INTERNAL_TOKEN_HEADER + " 의 sub 와 같아야 한다."))
                        .addSecuritySchemes(INTERNAL_TOKEN_SCHEME, new SecurityScheme()
                                .name(LoginMember.INTERNAL_TOKEN_HEADER)
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .description("게이트웨이가 서명한 내부 JWT. "
                                        + "로컬에서 서비스를 직접 호출할 때는 동일 시크릿으로 발급한 토큰을 넣는다.")));
    }
}
