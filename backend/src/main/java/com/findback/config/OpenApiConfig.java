package com.findback.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI findBackOpenApi() {
        return new OpenAPI().info(new Info()
                .title("FindBack API")
                .version("1.0.0")
                .description("""
                        REST API for FindBack, an intelligent lost & found platform. Authentication uses a \
                        server-side session cookie (FINDBACK_SESSION). State-changing requests must send the \
                        XSRF-TOKEN cookie value in the X-XSRF-TOKEN header; obtain it from GET /api/auth/csrf.""")
                .license(new License().name("MIT")));
    }
}
