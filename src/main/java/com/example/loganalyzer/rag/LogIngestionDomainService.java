package com.example.loganalyzer.rag;

import com.example.loganalyzer.domain.AnalysisJob;
import com.example.loganalyzer.rag.chunk.ChunkInfo;
import com.example.loganalyzer.rag.chunk.LogChunker;
import com.example.loganalyzer.rag.embedding.EmbeddingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 로그 데이터의 전처리 및 색인(Ingestion)을 담당하는 도메인 서비스 클래스입니다.
 * 이 서비스는 청크 생성, 임베딩을 통해 RAG 파이프라인에서 데이터를 검색 가능하게 만듭니다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LogIngestionDomainService {

    private final LogChunker logChunker;
    private final EmbeddingService embeddingService;
    private final LogStorageService logStorageService;

    /**
     * 로그 데이터를 청크로 분리하고 임베딩을 생성하여 저장소에 적재합니다.
     * 외부 API 호출 비중이 높아 재시도(Retry) 관리가 중요합니다.
     *
     * @param job 대상 분석 작업 엔티티
     */
    public void ingestLogData(AnalysisJob job) {
        // [중요: 멱등성(Idempotency) 보장 및 초기화]
        // 재시도(Retry) 시 기존에 생성된 로그 라인/청크 데이터와 충돌하거나,
        // 부분적으로 적재된 데이터가 섞이는 무결성 문제가 발생할 수 있습니다.
        // 이를 방지하기 위해 이 job의 기존 흔적들을 먼저 모두 삭제(초기화)합니다.
        logStorageService.resetJobArtifacts(job.getId());

        String rawText = job.getRawText();
        
        // 1. 로그 줄 분리 및 저장
        log.info("[Job {}] Step 1: 로그 줄 분리 파싱 시작", job.getId());
        List<String> lines = logChunker.splitLines(rawText);
        // 트랜잭션 경계를 가진 StorageService를 호출하여 데이터베이스 작업 위임
        logStorageService.saveLogLines(job, lines);

        // 2. 로그 청크(Chunk) 생성
        log.info("[Job {}] Step 2: 로그 청크(Chunk) 분할 작업 (총 {}줄 기준)", job.getId(), lines.size());
        List<ChunkInfo> chunkInfos = logChunker.createChunks(lines);
        log.info("[Job {}] 총 {}개의 청크 생성 완료", job.getId(), chunkInfos.size());

        // 3. 외부 API (OpenAI 등)를 통하여 임베딩 벡터값 생성
        // 이 과정에서 통신 지연이나 비용이 발생할 수 있으므로 실패를 방어해야 합니다.
        log.info("[Job {}] Step 3: 각 청크별 임베딩 벡터 생성 요청 중...", job.getId());
        List<String> chunkTexts = chunkInfos.stream().map(ChunkInfo::getText).toList();
        List<List<Double>> chunkEmbeddings = embeddingService.embedBatch(chunkTexts);
        
        List<String> chunkVectors = chunkEmbeddings.stream()
                .map(embeddingService::toVectorString)
                .toList();
                
        // 4. 스토리지 저장 (청크와 계산된 임베딩 벡터 동시 적재)
        // 저장 순서는 AnalysisJob -> LogLine -> LogChunk의 의존 방향을 지켜야 합니다.
        logStorageService.saveChunksWithVectors(job, chunkInfos, chunkVectors);
        
        log.info("[Job {}] 색인 및 적재 (Ingestion) 단계 완료", job.getId());
    }
}
