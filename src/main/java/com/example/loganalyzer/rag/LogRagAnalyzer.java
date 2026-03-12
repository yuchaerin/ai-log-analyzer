package com.example.loganalyzer.rag;

import com.example.loganalyzer.domain.AnalysisJob;
import com.example.loganalyzer.rag.dto.RagContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * RAG 기반 로그 분석 파이프라인 (Orchestrator)
 * 
 * 여러 도메인 서비스(LogIngestion, RagRetrieval, LlmAnalysis)를 
 * 호출하고 전체 분석 프로세스의 흐름(순서)만을 제어합니다.
 * 실제 비즈니스 로직(How)은 각 도메인 서비스가 응집력 있게 갖도록 분리되었습니다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LogRagAnalyzer {

    private final LogIngestionDomainService ingestionService;
    private final RagRetrievalDomainService retrievalService;
    private final LlmAnalysisDomainService llmAnalysisService;

    /**
     * 주어진 분석 작업을 실행하여 RAG 기반 로그 분석 결과를 생성합니다.
     *
     * @param job 분석할 작업 엔티티
     * @return 분석된 JSON 문자열 결과
     */
    public String analyze(AnalysisJob job) {
        log.info("[Job {}] 로그 분석 RAG 파이프라인 조율(Orchestration) 시작", job.getId());

        // Phase 1: Ingestion (로그 분리, 청크 분할, 벡터 임베딩 생성 및 DB 적재)
        // 멱등성 보장을 위한 초기화 로직은 ingestionService 내부에 캡슐화되어 있습니다.
        log.info("[Job {}] Phase 1. Ingestion (색인) 진행 중...", job.getId());
        ingestionService.ingestLogData(job);
        
        // Phase 2: Retrieval (의미 있는 에러 문맥 식별 및 관련 로그 청크 벡터 검색)
        log.info("[Job {}] Phase 2. Retrieval (검색) 진행 중...", job.getId());
        RagContext ragContext = retrievalService.retrieveRelevantContext(job);
        
        // Phase 3: Analysis (LLM 프롬프팅, 응답 생성 및 결과 JSON 정규화 검증)
        log.info("[Job {}] Phase 3. LLM Analysis (분석 및 검증) 진행 중...", job.getId());
        String finalJsonResult = llmAnalysisService.analyzeError(ragContext, job);
        
        log.info("[Job {}] 로그 분석 RAG 파이프라인 전체 과정 완료", job.getId());
        return finalJsonResult;
    }
}

