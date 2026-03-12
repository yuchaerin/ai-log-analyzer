package com.example.loganalyzer.rag.embedding;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * OpenAI Embeddings API를 사용하는 EmbeddingService 구현체
 */
@Service
@Slf4j
public class OpenAiEmbeddingService implements EmbeddingService {

    private final WebClient webClient;
    private final String model;
    private final String apiUrl;
    private final int expectedDimension;

    public OpenAiEmbeddingService(
            @Value("${openai.api-key}") String apiKey,
            @Value("${openai.embedding.model:text-embedding-3-small}") String model,
            @Value("${openai.embedding.url:https://api.openai.com/v1/embeddings}") String apiUrl,
            @Value("${openai.embedding.dimension:1536}") int expectedDimension,
            @Value("${openai.timeout.connect-ms:5000}") int connectTimeoutMs,
            @Value("${openai.timeout.read-seconds:30}") int readTimeoutSeconds,
            @Value("${openai.timeout.response-seconds:60}") int responseTimeoutSeconds
    ) {
        if (expectedDimension <= 0) {
            throw new IllegalArgumentException("openai.embedding.dimension 설정값은 양수여야 합니다.");
        }

        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs)
                .responseTimeout(Duration.ofSeconds(responseTimeoutSeconds))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(readTimeoutSeconds, TimeUnit.SECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(readTimeoutSeconds, TimeUnit.SECONDS)));

        this.webClient = WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();

        this.model = model;
        this.apiUrl = apiUrl;
        this.expectedDimension = expectedDimension;
    }

    @Override
    public List<Double> embed(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("임베딩 입력 텍스트는 null 또는 blank일 수 없습니다.");
        }

        List<List<Double>> result = embedBatch(List.of(text));
        if (result.isEmpty()) {
            throw new IllegalStateException("단일 임베딩 결과가 비어 있습니다.");
        }
        return result.get(0);
    }

    @Override
    public List<List<Double>> embedBatch(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }

        validateInputs(texts);

        log.debug("OpenAI 일괄 임베딩 요청 - 개수: {}, model: {}", texts.size(), model);

        EmbeddingRequest requestBody = new EmbeddingRequest(model, texts);

        try {
            EmbeddingResponse response = webClient.post()
                    .uri(apiUrl)
                    .bodyValue(requestBody)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, clientResponse ->
                            clientResponse.bodyToMono(String.class)
                                    .map(body -> new IllegalStateException(
                                            "OpenAI 임베딩 API 호출 실패. status=%d, body=%s"
                                                    .formatted(clientResponse.statusCode().value(), body)
                                    )))
                    .bodyToMono(EmbeddingResponse.class)
                    .block();

            List<List<Double>> embeddings = parseEmbeddings(response, texts.size());

            if (embeddings.size() != texts.size()) {
                throw new IllegalStateException("임베딩 개수 불일치: 예상=%d, 실제=%d"
                        .formatted(texts.size(), embeddings.size()));
            }

            return embeddings;

        } catch (WebClientResponseException e) {
            log.error("OpenAI 임베딩 API 응답 오류 - status: {}, body: {}",
                    e.getStatusCode(), e.getResponseBodyAsString(), e);
            throw new IllegalStateException("OpenAI 임베딩 API 응답 오류가 발생했습니다.", e);
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("OpenAI 임베딩 API 호출 중 예외 발생", e);
            throw new IllegalStateException("임베딩 생성 중 오류가 발생했습니다.", e);
        }
    }

    private void validateInputs(List<String> texts) {
        for (int i = 0; i < texts.size(); i++) {
            String text = texts.get(i);
            if (text == null || text.isBlank()) {
                throw new IllegalArgumentException("임베딩 입력 텍스트는 null 또는 blank일 수 없습니다. index=" + i);
            }
        }
    }

    private List<List<Double>> parseEmbeddings(EmbeddingResponse response, int expectedCount) {
        if (response == null || response.data == null || response.data.isEmpty()) {
            throw new IllegalStateException("유효하지 않은 임베딩 응답: data 배열이 비어 있습니다.");
        }

        List<EmbeddingData> sorted = new ArrayList<>(response.data);
        sorted.sort(Comparator.comparingInt(item -> item.index));

        validateIndexes(sorted, expectedCount);

        List<List<Double>> embeddings = new ArrayList<>(sorted.size());
        for (EmbeddingData item : sorted) {
            if (item.embedding == null || item.embedding.isEmpty()) {
                throw new IllegalStateException("유효하지 않은 임베딩 응답: embedding 배열이 비어 있습니다. index=" + item.index);
            }

            validateDimension(item.embedding.size());
            embeddings.add(item.embedding);
        }

        return embeddings;
    }

    private void validateIndexes(List<EmbeddingData> sorted, int expectedCount) {
        Set<Integer> indexes = new HashSet<>();
        for (EmbeddingData item : sorted) {
            if (item.index < 0 || item.index >= expectedCount) {
                throw new IllegalStateException("유효하지 않은 임베딩 index 값입니다. index=" + item.index);
            }
            if (!indexes.add(item.index)) {
                throw new IllegalStateException("중복된 임베딩 index 값입니다. index=" + item.index);
            }
        }

        if (indexes.size() != expectedCount) {
            throw new IllegalStateException("임베딩 index 누락 또는 개수 불일치가 발생했습니다. expected=" + expectedCount + ", actual=" + indexes.size());
        }
    }

    private void validateDimension(int actualDimension) {
        if (actualDimension != expectedDimension) {
            throw new IllegalStateException("임베딩 차원 불일치: 예상=%d, 실제=%d, model=%s"
                    .formatted(expectedDimension, actualDimension, model));
        }
    }

    private record EmbeddingRequest(
            String model,
            Object input
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class EmbeddingResponse {
        public List<EmbeddingData> data;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class EmbeddingData {
        public int index;
        public List<Double> embedding;
    }
}