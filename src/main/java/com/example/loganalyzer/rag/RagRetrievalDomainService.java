package com.example.loganalyzer.rag;

import com.example.loganalyzer.domain.AnalysisJob;
import com.example.loganalyzer.domain.LogChunk;
import com.example.loganalyzer.rag.chunk.LogChunker;
import com.example.loganalyzer.rag.dto.RagContext;
import com.example.loganalyzer.rag.embedding.EmbeddingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.regex.Pattern;

/**
 * RAG 검출(Retrieval) 관련 도메인 로직을 전담합니다.
 * 에러 문장을 탐지하고, 관련된 로그 청크를 벡터 DB에서 검색하여
 * LLM 분석을 수행하기 위한 'RagContext' 객체를 준비합니다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RagRetrievalDomainService {

    private final LogChunker logChunker;
    private final EmbeddingService embeddingService;
    private final LogStorageService logStorageService;

    @Value("${rag.search.top-k:8}")
    private int topK;

    // Critical 레벨 패턴: 즉시 대응이 필요한 심각한 에러
    private static final Pattern CRITICAL_PATTERN = Pattern.compile(
            "(ERROR|FATAL|Exception|SEVERE|CRITICAL|Caused by|Traceback|panic|OOM|OutOfMemory)",
            Pattern.CASE_INSENSITIVE);

    // Warning 레벨 패턴: 주의가 필요한 경고성 로그
    private static final Pattern WARNING_PATTERN = Pattern.compile(
            "(WARN|FAILED|failure|refused|timeout|retry|degraded|unreachable)",
            Pattern.CASE_INSENSITIVE);

    @PostConstruct
    void validateConfig() {
        if (topK <= 0) {
            throw new IllegalArgumentException("rag.search.top-k 설정값은 0보다 커야 합니다");
        }
    }

    /**
     * 분석 작업(job)에서 가장 결정적인 에러 문맥을 추출하고
     * 그와 유사한 정보(관련 청크)를 벡터 검색하여 반환합니다.
     *
     * @param job 분석할 작업 엔티티
     * @return 에러 문맥과 검색된 유사 로그 청크를 담은 레코드 반환
     */
    public RagContext retrieveRelevantContext(AnalysisJob job) {
        log.info("[Job {}] Step 4: 에러 문맥(Error Context) 우선순위 추출 시작", job.getId());
        
        List<String> lines = logChunker.splitLines(job.getRawText());
        String errorContext = extractErrorSentences(lines);
        log.info("[Job {}] 추출된 에러 컨텍스트 길이: {} characters", job.getId(), errorContext.length());

        log.info("[Job {}] Step 5: 에러 컨텍스트의 임베딩 변환 및 벡터 유사도 검색 준비 (topK={})", job.getId(), topK);
        List<Double> queryEmbedding = embeddingService.embed(errorContext);
        String queryVector = embeddingService.toVectorString(queryEmbedding);
        
        log.info("[Job {}] 벡터 유사도 기반 관련 로그 청크 DB 조회 진행", job.getId());
        List<LogChunk> relevantChunks = logStorageService.findSimilarChunks(job.getId(), queryVector, topK);
        log.info("[Job {}] 연관 로그 청크 {}건 검색 완료", job.getId(), relevantChunks.size());
        
        return new RagContext(errorContext, relevantChunks);
    }

    /**
     * 로그에서 장애 해결의 단서가 될 에러 관련 문장을 우선순위 기반으로 추출합니다.
     *
     * [추출 전략]
     * 1. Critical 패턴 매칭 (ERROR, FATAL 등) → 발견 시 즉시 사용
     * 2. Warning 패턴 매칭 (WARN, timeout 등) → Critical이 없을 때 대안으로 사용
     * 3. Fallback: 둘 다 없으면 마지막 50줄 사용 → 최후의 수단
     */
    private String extractErrorSentences(List<String> lines) {
        List<String> criticalLines = lines.stream()
                .filter(line -> CRITICAL_PATTERN.matcher(line).find())
                .toList();

        if (!criticalLines.isEmpty()) {
            log.debug("Critical 패턴 매칭 성공: 총 {}줄 발견", criticalLines.size());
            return limitAndJoin(criticalLines, 30);
        }

        List<String> warningLines = lines.stream()
                .filter(line -> WARNING_PATTERN.matcher(line).find())
                .toList();

        if (!warningLines.isEmpty()) {
            log.debug("Warning 패턴 매칭 (Critical 없음): 총 {}줄 발견", warningLines.size());
            return limitAndJoin(warningLines, 30);
        }

        log.debug("에러/경고 패턴 없음 → Fallback: 마지막 발생 50줄 범위 사용");
        int start = Math.max(0, lines.size() - 50);
        return limitAndJoin(lines.subList(start, lines.size()), 30);
    }

    /**
     * 너무 많은 문맥이 LLM 컨텍스트 공간을 초과하지 않도록 줄 수를 제한(maxLines)하고 문자열로 병합합니다.
     */
    private String limitAndJoin(List<String> lines, int maxLines) {
        if (lines.size() > maxLines) {
            lines = lines.subList(0, maxLines);
        }
        return String.join("\n", lines);
    }
}
