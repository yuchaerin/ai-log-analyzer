package com.example.loganalyzer.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("AI Log Analyzer API")
                        .description("RAG 기반 로그 분석 백엔드 API.\n\n"
                                + "애플리케이션 로그를 입력받아 Vector Search + LLM을 활용하여 "
                                + "장애 원인 분석과 해결 가이드를 제공합니다.")
                        .version("v1.0.0")
                        .contact(new Contact()
                                .name("AI Log Analyzer Team")
                                .email("support@example.com"))
                        .license(new License()
                                .name("MIT License")
                                .url("https://opensource.org/licenses/MIT")))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("Local 개발 서버")));
    }
}
