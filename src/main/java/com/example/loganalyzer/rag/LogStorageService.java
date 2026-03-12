package com.example.loganalyzer.rag;

import com.example.loganalyzer.domain.AnalysisJob;
import com.example.loganalyzer.domain.LogChunk;
import com.example.loganalyzer.domain.LogLine;
import com.example.loganalyzer.rag.chunk.ChunkInfo;
import com.example.loganalyzer.repository.LogChunkRepository;
import com.example.loganalyzer.repository.LogLineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LogStorageService {

    private final LogLineRepository logLineRepository;
    private final LogChunkRepository logChunkRepository;

    /**
     * 특정 작업(jobId)과 관련된 기존의 로그 청크 및 로그 라인 데이터를 모두 삭제하여 초기화합니다.
     *
     * @param jobId 삭제할 대상 작업의 ID
     */
    @Transactional
    public void resetJobArtifacts(UUID jobId) {
        logChunkRepository.deleteByJobId(jobId);
        logLineRepository.deleteByJobId(jobId);
    }

    /**
     * 로그 텍스트를 줄 단위로 분리한 목록을 데이터베이스에 저장합니다.
     *
     * @param job 대상 분석 작업
     * @param lines 저장할 로그 라인 리스트
     */
    @Transactional
    public void saveLogLines(AnalysisJob job, List<String> lines) {
        List<LogLine> entities = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            entities.add(LogLine.builder()
                    .job(job)
                    .lineNo(i + 1)
                    .text(lines.get(i))
                    .build());
        }
        logLineRepository.saveAll(entities);
    }

    /**
     * 생성된 로그 청크와 그에 대응하는 임베딩 벡터를 데이터베이스에 함께 저장합니다.
     *
     * @param job 대상 분석 작업
     * @param chunkInfos 로그 청크 정보 리스트
     * @param embeddingVectors 각 청크에 대한 임베딩 벡터 문자열 리스트
     */
    @Transactional
    public void saveChunksWithVectors(AnalysisJob job, List<ChunkInfo> chunkInfos, List<String> embeddingVectors) {
        if (chunkInfos.size() != embeddingVectors.size()) {
            throw new IllegalArgumentException("Chunk와 임베딩 벡터의 개수가 일치하지 않습니다");
        }

        for (int i = 0; i < chunkInfos.size(); i++) {
            ChunkInfo info = chunkInfos.get(i);
            logChunkRepository.insertWithVector(
                    job.getId(),
                    info.getStartLine(),
                    info.getEndLine(),
                    info.getText(),
                    embeddingVectors.get(i));
        }
    }

    /**
     * 질의 벡터와 유사도가 높은 로그 청크 목록을 특정 작업 ID 내에서 조회합니다.
     * 외부 레포지토리 의존성을 서비스로 감추고 캡슐화합니다.
     *
     * @param jobId 검색할 대상 분석 작업의 ID
     * @param queryVector 찾고자 하는 기준점(에러 내용)의 임베딩된 벡터 문자열
     * @param topK 반환받고자 하는 최대 유사 청크 수
     * @return 검색된 로그 청크 엔티티 리스트
     */
    @Transactional(readOnly = true)
    public List<LogChunk> findSimilarChunks(UUID jobId, String queryVector, int topK) {
        return logChunkRepository.findSimilarChunks(jobId, queryVector, topK);
    }
}

