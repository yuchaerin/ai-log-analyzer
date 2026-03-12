package com.example.loganalyzer.rag.embedding;

import java.util.List;

/**
 * 텍스트를 벡터 임베딩으로 변환하는 서비스 인터페이스.
 * OpenAI, Ollama 등 다양한 구현체로 교체 가능하도록 설계합니다.
 */
public interface EmbeddingService {

    /**
     * 주어진 텍스트에 대한 임베딩 벡터를 반환합니다.
     *
     * @param text 임베딩할 텍스트
     * @return 임베딩 벡터 (float 리스트)
     */
    List<Double> embed(String text);

    /**
     * 여러 텍스트를 한 번에 임베딩합니다.
     * 기본 구현은 단건 embed를 반복 호출합니다.
     */
    default List<List<Double>> embedBatch(List<String> texts) {
        return texts.stream()
                .map(this::embed)
                .toList();
    }

    /**
     * 임베딩 벡터를 pgvector에 저장 가능한 문자열 형태로 변환합니다.
     * 형식: "[0.1,0.2,...,0.n]"
     */
    default String toVectorString(List<Double> embedding) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < embedding.size(); i++) {
            if (i > 0)
                sb.append(",");
            sb.append(embedding.get(i));
        }
        sb.append("]");
        return sb.toString();
    }
}
