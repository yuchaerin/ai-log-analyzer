package com.example.loganalyzer.rag.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

/**
 * OpenAI Chat Completions API를 사용하는 LlmService 구현체.
 */
@Service
@Slf4j
public class OpenAiLlmService implements LlmService {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final String model;
    private final String apiUrl;
    private final int maxTokens;
    private final double temperature;

    public OpenAiLlmService(
            @Value("${openai.api-key}") String apiKey,
            @Value("${openai.chat.model:gpt-4o}") String model,
            @Value("${openai.chat.url:https://api.openai.com/v1/chat/completions}") String apiUrl,
            @Value("${openai.chat.max-tokens:4096}") int maxTokens,
            @Value("${openai.chat.temperature:0.2}") double temperature,
            ObjectMapper objectMapper) {
        this.webClient = WebClient.builder()
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(10 * 1024 * 1024))
                .build();
        this.objectMapper = objectMapper;
        this.model = model;
        this.apiUrl = apiUrl;
        this.maxTokens = maxTokens;
        this.temperature = temperature;
    }

    @Override
    public String chat(String systemPrompt, String userPrompt) {
        log.debug("OpenAI Chat 요청 - model: {}, temperature: {}", model, temperature);

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "max_tokens", maxTokens,
                "temperature", temperature,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)));

        try {
            String response = webClient.post()
                    .uri(apiUrl)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            JsonNode root = objectMapper.readTree(response);
            String content = root.path("choices").get(0).path("message").path("content").asText();

            log.debug("LLM 응답 수신 완료 - 응답 길이: {}", content.length());
            return content;

        } catch (Exception e) {
            log.error("OpenAI Chat API 호출 실패", e);
            throw new RuntimeException("LLM 호출 실패: " + e.getMessage(), e);
        }
    }
}
