package com.aquamekong.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    public static final String PARTNER_SECURITY_SCHEME = "PartnerApiKey";

    @Bean
    public OpenAPI aquaMekongOpenAPI() {
        return new OpenAPI()
                .components(new Components().addSecuritySchemes(
                        PARTNER_SECURITY_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-API-Key")
                                .description("API key đối tác (tiền tố amk_) cấp bởi quản trị viên")
                ))
                .info(new Info()
                        .title("AquaMekong API")
                        .description("API hệ thống Giám sát & Dự báo Thủy văn / Xâm nhập mặn ĐBSCL")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("AquaMekong Team")
                                .email("dev@aquamekong.vn"))
                        .license(new License()
                                .name("MIT License")
                                .url("https://opensource.org/licenses/MIT")))
                .servers(List.of(
                        new Server().url("/").description("Same Origin"),
                        new Server().url("http://localhost:8080").description("Local Development"),
                        new Server().url("https://api.aquamekong.vn").description("Production")
                ));
    }

    @Bean
    public GroupedOpenApi appApi() {
        return GroupedOpenApi.builder()
                .group("app")
                .displayName("AquaMekong App API")
                .pathsToMatch("/api/v1/**")
                .build();
    }

    @Bean
    public GroupedOpenApi partnerApi() {
        return GroupedOpenApi.builder()
                .group("partner")
                .displayName("Partner API (v1)")
                .pathsToMatch("/api/partner/v1/**")
                .addOpenApiCustomizer(openApi -> openApi
                        .info(new Info()
                                .title("AquaMekong Partner API")
                                .description("API chỉ đọc dành cho doanh nghiệp và dự án (/api/partner/v1/**). "
                                        + "Xác thực qua header X-API-Key, hỗ trợ xuất CSV (UTF-8 BOM) và webhook ký HMAC-SHA256. "
                                        + "Số đo thô theo giờ của cảm biến RYNAN mặc định tắt cho tới khi có văn bản đồng ý.")
                                .version("1.0.0"))
                        .addSecurityItem(new SecurityRequirement().addList(PARTNER_SECURITY_SCHEME)))
                .build();
    }
}
