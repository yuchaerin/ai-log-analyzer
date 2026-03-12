package com.example.loganalyzer.service;

import com.example.loganalyzer.domain.AnalysisJob;
import com.example.loganalyzer.domain.AnalysisResult;
import com.example.loganalyzer.domain.JobStatus;
import com.example.loganalyzer.dto.AnalysisResultResponse;
import com.example.loganalyzer.dto.AnalyzeRequest;
import com.example.loganalyzer.dto.AnalyzeResponse;
import com.example.loganalyzer.dto.JobHistoryResponse;
import com.example.loganalyzer.rag.LogRagAnalyzer;
import com.example.loganalyzer.repository.AnalysisJobRepository;
import com.example.loganalyzer.repository.AnalysisResultRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalysisService {

    private final AnalysisJobRepository jobRepository;
    private final AnalysisResultRepository resultRepository;
    private final LogRagAnalyzer logRagAnalyzer;
    private final ObjectMapper objectMapper;

    /**
     * 분석 작업을 제출하고 비동기로 처리를 시작합니다.
     */
    @Transactional
    public AnalyzeResponse submitAnalysis(AnalyzeRequest request) {
        AnalysisJob job = AnalysisJob.builder()
                .title(request.getTitle())
                .rawText(request.getRawText())
                .build();
        job.prePersist();
        job = jobRepository.save(job);

        log.info("분석 작업 생성됨: jobId={}", job.getId());

        // 비동기로 분석 실행
        executeAnalysis(job.getId());

        return new AnalyzeResponse(job.getId().toString());
    }

    /**
     * 비동기 분석 실행.
     */
    @Async("analysisExecutor")
    public void executeAnalysis(UUID jobId) {
        log.info("분석 시작: jobId={}", jobId);
        AnalysisJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new RuntimeException("작업을 찾을 수 없습니다: " + jobId));

        try {
            // 상태 변경: PROCESSING
            job.setStatus(JobStatus.PROCESSING);
            jobRepository.save(job);

            // RAG 분석 실행
            String resultJson = logRagAnalyzer.analyze(job);

            // 결과 저장
            saveResult(job, resultJson);

            // 상태 변경: COMPLETED
            job.setStatus(JobStatus.COMPLETED);
            jobRepository.save(job);

            log.info("분석 완료: jobId={}", jobId);

        } catch (Exception e) {
            log.error("분석 실패: jobId={}", jobId, e);
            job.setStatus(JobStatus.FAILED);
            jobRepository.save(job);
        }
    }

    /**
     * 분석 결과를 저장하거나 기존 결과를 업데이트합니다.
     * JSON 파싱 실패 시 원본 문자열을 그대로 저장하며 요약은 "파싱 실패"로 기록합니다.
     *
     * @param job 분석 작업
     * @param resultJson 분석 결과 JSON 문자열
     */
    private void saveResult(AnalysisJob job, String resultJson) {
        AnalysisResult result = resultRepository.findByJobId(job.getId())
                .orElseGet(() -> AnalysisResult.builder().job(job).build());

        try {
            JsonNode root = objectMapper.readTree(resultJson);
            String summary = root.has("summary") ? root.get("summary").asText() : "";
            result.setSummary(summary);
            result.setResultJson(resultJson);
            resultRepository.save(result);
        } catch (JsonProcessingException e) {
            log.warn("결과 JSON 파싱 실패, 원본 저장: {}", e.getMessage());
            result.setSummary("파싱 실패");
            result.setResultJson(resultJson);
            resultRepository.save(result);
        }
    }

    /**
     * 분석 결과를 조회합니다.
     */
    @Transactional(readOnly = true)
    public AnalysisResultResponse getResult(UUID jobId) {
        AnalysisJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new RuntimeException("작업을 찾을 수 없습니다: " + jobId));

        AnalysisResultResponse response = new AnalysisResultResponse();
        response.setJobId(job.getId().toString());
        response.setTitle(job.getTitle());
        response.setRawText(job.getRawText());
        response.setStatus(job.getStatus().name());

        if (job.getStatus() == JobStatus.COMPLETED) {
            resultRepository.findByJobId(jobId).ifPresent(resultValue -> {
                response.setSummary(resultValue.getSummary());
                try {
                    JsonNode root = objectMapper.readTree(resultValue.getResultJson());
                    if (root.has("top_causes")) {
                        List<AnalysisResultResponse.TopCause> topCauses = new ArrayList<>();
                        for (JsonNode causeNode : root.get("top_causes")) {
                            AnalysisResultResponse.TopCause cause = objectMapper.treeToValue(
                                    causeNode, AnalysisResultResponse.TopCause.class);
                            topCauses.add(cause);
                        }
                        response.setTopCauses(topCauses);
                    }
                } catch (JsonProcessingException e) {
                    log.warn("결과 JSON 파싱 실패", e);
                }
            });
        }

        return response;
    }

    /**
     * 분석 히스토리 목록을 조회합니다.
     */
    @Transactional(readOnly = true)
    public List<JobHistoryResponse> getHistory() {
        return jobRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(job -> new JobHistoryResponse(
                        job.getId().toString(),
                        job.getTitle(),
                        job.getStatus().name(),
                        job.getCreatedAt()))
                .collect(Collectors.toList());
    }

    /**
     * 페이징된 분석 히스토리를 조회합니다.
     */
    @Transactional(readOnly = true)
    public Page<JobHistoryResponse> getHistoryPaged(int page, int size) {
        Page<AnalysisJob> jobPage = jobRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size));
        return jobPage.map(job -> new JobHistoryResponse(
                job.getId().toString(),
                job.getTitle(),
                job.getStatus().name(),
                job.getCreatedAt()));
    }
}
