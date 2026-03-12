package com.example.loganalyzer.rag;

import com.example.loganalyzer.domain.AnalysisJob;
import com.example.loganalyzer.domain.LogChunk;
import com.example.loganalyzer.domain.LogLine;
import com.example.loganalyzer.rag.chunk.ChunkInfo;
import com.example.loganalyzer.rag.chunk.LogChunker;
import com.example.loganalyzer.rag.embedding.EmbeddingService;
import com.example.loganalyzer.rag.llm.LlmService;
import com.example.loganalyzer.repository.LogChunkRepository;
import com.example.loganalyzer.repository.LogLineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * RAG 기반 로그 분석 파이프라인.
 *
 * 처리 흐름:
 * 1. 로그 줄 분리 및 저장
 * 2. 로그 chunk 생성
 * 3. 각 chunk embedding 생성 및 저장
 * 4. 에러 문장 추출
 * 5. Vector similarity search
 * 6. LLM 프롬프트 생성 및 호출
 * 7. JSON 응답 반환
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LogRagAnalyzer {

    private final LogChunker logChunker;
    private final EmbeddingService embeddingService;
    private final LlmService llmService;
    private final LogLineRepository logLineRepository;
    private final LogChunkRepository logChunkRepository;

    @Value("${rag.search.top-k:8}")
    private int topK;

    // Critical 레벨 패턴: 즉시 대응이 필요한 심각한 에러
    private static final Pattern CRITICAL_PATTERN = Pattern.compile(
            ".*(ERROR|FATAL|Exception|SEVERE|CRITICAL|Caused by|Traceback|panic|OOM|OutOfMemory).*",
            Pattern.CASE_INSENSITIVE);

    // Warning 레벨 패턴: 주의가 필요한 경고성 로그
    private static final Pattern WARNING_PATTERN = Pattern.compile(
            ".*(WARN|FAILED|failure|refused|timeout|retry|degraded|unreachable).*",
            Pattern.CASE_INSENSITIVE);

    /**
     * 전체 RAG 분석 파이프라인을 실행합니다.
     *
     * @param job 분석 작업
     * @return LLM이 생성한 분석 결과 JSON 문자열
     */
    public String analyze(AnalysisJob job) {
        String rawText = job.getRawText();

        // 1. 로그 줄 분리 및 저장
        log.info("[Job {}] Step 1: 로그 줄 분리", job.getId());
        List<String> lines = logChunker.splitLines(rawText);
        saveLogLines(job, lines);

        // 2. 로그 chunk 생성
        log.info("[Job {}] Step 2: 로그 chunk 생성 ({}줄)", job.getId(), lines.size());
        List<ChunkInfo> chunkInfos = logChunker.createChunks(lines);
        log.info("[Job {}] {} 개의 chunk 생성됨", job.getId(), chunkInfos.size());

        // 3. 각 chunk embedding 생성 및 저장
        log.info("[Job {}] Step 3: Embedding 생성", job.getId());
        List<LogChunk> savedChunks = saveChunksWithEmbeddings(job, chunkInfos);

        // 4. 에러 문장 추출
        log.info("[Job {}] Step 4: 에러 문장 추출", job.getId());
        String errorContext = extractErrorSentences(lines);
        log.info("[Job {}] 추출된 에러 컨텍스트 길이: {}", job.getId(), errorContext.length());

        // 5. Vector similarity search
        log.info("[Job {}] Step 5: Vector similarity search (topK={})", job.getId(), topK);
        List<Double> queryEmbedding = embeddingService.embed(errorContext);
        String queryVector = embeddingService.toVectorString(queryEmbedding);
        List<LogChunk> relevantChunks = logChunkRepository.findSimilarChunks(job.getId(), queryVector, topK);
        log.info("[Job {}] {} 개의 관련 chunk 검색됨", job.getId(), relevantChunks.size());

        // 6. LLM 프롬프트 생성 및 호출
        log.info("[Job {}] Step 6: LLM 호출", job.getId());
        String systemPrompt = buildSystemPrompt();
        String userPrompt = buildUserPrompt(errorContext, relevantChunks);
        String llmResponse = llmService.chat(systemPrompt, userPrompt);

        // 7. JSON 응답 정리
        log.info("[Job {}] Step 7: 응답 정리", job.getId());
        return cleanJsonResponse(llmResponse);
    }

    private void saveLogLines(AnalysisJob job, List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            LogLine logLine = LogLine.builder()
                    .job(job)
                    .lineNo(i + 1)
                    .text(lines.get(i))
                    .build();
            logLineRepository.save(logLine);
        }
    }

    @Transactional
    private List<LogChunk> saveChunksWithEmbeddings(AnalysisJob job, List<ChunkInfo> chunkInfos) {
        return chunkInfos.stream().map(info -> {
            List<Double> embedding = embeddingService.embed(info.getText());
            String embeddingStr = embeddingService.toVectorString(embedding);

            logChunkRepository.insertWithVector(
                    job.getId(),
                    info.getStartLine(),
                    info.getEndLine(),
                    info.getText(),
                    embeddingStr);

            return LogChunk.builder()
                    .job(job)
                    .startLine(info.getStartLine())
                    .endLine(info.getEndLine())
                    .text(info.getText())
                    .embedding(embeddingStr)
                    .build();
        }).collect(Collectors.toList());
    }

    /**
     * 로그에서 에러 관련 문장을 심각도 기반 우선순위로 추출합니다.
     *
     * 추출 전략:
     * 1) Critical 패턴 매칭 (ERROR, FATAL, Exception 등) → 발견 시 사용
     * 2) Warning 패턴 매칭 (WARN, FAILED, timeout 등) → Critical이 없을 때 사용
     * 3) Fallback: 마지막 50줄 사용 → 둘 다 없을 때 사용
     */
    private String extractErrorSentences(List<String> lines) {
        // 1단계: Critical 패턴 매칭
        List<String> criticalLines = lines.stream()
                .filter(line -> CRITICAL_PATTERN.matcher(line).matches())
                .collect(Collectors.toList());

        if (!criticalLines.isEmpty()) {
            log.debug("Critical 패턴 매칭: {}줄 발견", criticalLines.size());
            return limitAndJoin(criticalLines, 30);
        }

        // 2단계: Warning 패턴 매칭
        List<String> warningLines = lines.stream()
                .filter(line -> WARNING_PATTERN.matcher(line).matches())
                .collect(Collectors.toList());

        if (!warningLines.isEmpty()) {
            log.debug("Warning 패턴 매칭: {}줄 발견 (Critical 없음)", warningLines.size());
            return limitAndJoin(warningLines, 30);
        }

        // 3단계: Fallback - 마지막 50줄 사용
        log.debug("에러/경고 패턴 매칭 없음 → Fallback: 마지막 50줄 사용");
        int start = Math.max(0, lines.size() - 50);
        List<String> fallbackLines = lines.subList(start, lines.size());
        return limitAndJoin(fallbackLines, 30);
    }

    /**
     * 줄 목록을 최대 maxLines까지 제한하고 개행으로 합칩니다.
     */
    private String limitAndJoin(List<String> lines, int maxLines) {
        if (lines.size() > maxLines) {
            lines = lines.subList(0, maxLines);
        }
        return String.join("\n", lines);
    }

    private String buildSystemPrompt() {
        return """
                당신은 시니어 SRE(Site Reliability Engineer)이자 로그 분석 전문가입니다.
                주어진 로그 청크를 분석하여 장애 원인을 진단하고 해결 가이드를 제공합니다.

                반드시 아래 JSON 형식으로만 응답하세요. 다른 텍스트는 포함하지 마세요.

                {
                  "summary": "로그 전체에 대한 간결한 요약 (1~3문장)",
                  "top_causes": [
                    {
                      "title": "원인 제목",
                      "probability": 0.0,
                      "why": ["원인에 대한 상세 설명"],
                      "quick_checks": ["즉시 확인할 수 있는 항목"],
                      "deep_checks": ["추가로 심층 확인할 항목"],
                      "citations": [{"startLine": 0, "endLine": 0}]
                    }
                  ]
                }

                규칙:
                - top_causes는 확률(probability) 내림차순으로 정렬하세요.
                - probability의 합은 1.0 이하여야 합니다.
                - citations의 startLine/endLine은 로그 원본의 줄 번호입니다.
                - 한국어로 작성하세요.
                """;
    }

    private String buildUserPrompt(String errorContext, List<LogChunk> relevantChunks) {
        StringBuilder sb = new StringBuilder();
        sb.append("== 주요 에러 로그 ==\n");
        sb.append(errorContext);
        sb.append("\n\n== 관련 로그 청크 (Vector Search 결과) ==\n");

        for (LogChunk chunk : relevantChunks) {
            sb.append(String.format("\n--- [Line %d ~ %d] ---\n", chunk.getStartLine(), chunk.getEndLine()));
            sb.append(chunk.getText());
            sb.append("\n");
        }

        sb.append("\n위 로그를 분석하여 장애 원인과 해결 방법을 JSON 형식으로 제공해주세요.");
        return sb.toString();
    }

    /**
     * LLM 응답에서 순수 JSON만 추출합니다 (markdown 코드블록 제거 등).
     */
    private String cleanJsonResponse(String response) {
        String cleaned = response.trim();

        // ```json ... ``` 코드블록 제거
        if (cleaned.startsWith("```")) {
            int start = cleaned.indexOf('\n');
            int end = cleaned.lastIndexOf("```");
            if (start != -1 && end > start) {
                cleaned = cleaned.substring(start + 1, end).trim();
            }
        }

        return cleaned;
    }
}
