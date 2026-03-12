package com.example.loganalyzer.rag.dto;

import com.example.loganalyzer.domain.LogChunk;
import java.util.List;

/**
 * RAG 검색 결과를 담는 DTO 레코드.
 * 에러 문장(error context)과 관련된 로그 청크들을 포함하여 LLM 분석 서비스에 전달됩니다.
 */
public record RagContext(
        String errorContext,
        List<LogChunk> relevantChunks
) {}
