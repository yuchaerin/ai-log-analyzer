package com.example.loganalyzer.rag.llm;

/**
 * LLM(Large Language Model) 서비스 인터페이스.
 * OpenAI, Ollama 등 다양한 구현체로 교체 가능하도록 설계합니다.
 */
public interface LlmService {

    /**
     * System prompt와 User prompt를 전달하여 LLM 응답을 받습니다.
     *
     * @param systemPrompt 시스템 프롬프트 (역할/규칙 지정)
     * @param userPrompt   사용자 프롬프트 (분석 요청)
     * @return LLM의 응답 텍스트
     */
    String chat(String systemPrompt, String userPrompt);
}
