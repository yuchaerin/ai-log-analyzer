package com.example.loganalyzer.rag.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * OpenAI Embeddings API를 사용하는 EmbeddingService 구현체.
 */
@Service
@Slf4j
public class OpenAiEmbeddingService implements EmbeddingService {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final String model;
    private final String apiUrl;

    public OpenAiEmbeddingService(
            @Value("${openai.api-key}") String apiKey,
            @Value("${openai.embedding.model:text-embedding-ada-002}") String model,
            @Value("${openai.embedding.url:https://api.openai.com/v1/embeddings}") String apiUrl,
            ObjectMapper objectMapper) {
        this.webClient = WebClient.builder()
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.objectMapper = objectMapper;
        this.model = model;
        this.apiUrl = apiUrl;
    }

    @Override
    public List<Double> embed(String text) {
        log.debug("OpenAI Embedding 요청 - 텍스트 길이: {}", text.length());

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "input", text);

        try {
            String response = webClient.post()
                    .uri(apiUrl)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            JsonNode root = objectMapper.readTree(response);
            JsonNode embeddingArray = root.path("data").get(0).path("embedding");

            List<Double> embedding = new ArrayList<>();
            for (JsonNode value : embeddingArray) {
                embedding.add(value.asDouble());
            }

            log.debug("임베딩 생성 완료 - 차원: {}", embedding.size());
            return embedding;

        } catch (Exception e) {
            log.error("OpenAI Embedding API 호출 실패", e);
            throw new RuntimeException("Embedding 생성 실패: " + e.getMessage(), e);
        }
    }
}
