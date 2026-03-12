package com.example.loganalyzer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "로그 분석 결과 응답")
public class AnalysisResultResponse {

    @Schema(description = "분석 작업 ID", example = "550e8400-e29b-41d4-a716-446655440000")
    private String jobId;

    @Schema(description = "분석 제목", example = "프로덕션 서버 장애 로그", nullable = true)
    private String title;

    @Schema(description = "원본 로그 텍스트", nullable = true)
    private String rawText;

    @Schema(description = "분석 상태 (PENDING, PROCESSING, COMPLETED, FAILED)", example = "COMPLETED")
    private String status;

    @Schema(description = "로그 전체 요약", example = "DB 커넥션 풀이 고갈되어 전체 서비스가 중단된 장애입니다.", nullable = true)
    private String summary;

    @JsonProperty("top_causes")
    @Schema(description = "추정 원인 목록 (확률 내림차순)", nullable = true)
    private List<TopCause> topCauses;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "추정 원인")
    public static class TopCause {

        @Schema(description = "원인 제목", example = "DB Connection Pool 고갈")
        private String title;

        @Schema(description = "발생 확률 (0.0 ~ 1.0)", example = "0.85")
        private Double probability;

        @Schema(description = "원인에 대한 상세 설명 목록")
        private List<String> why;

        @JsonProperty("quick_checks")
        @Schema(description = "즉시 확인할 수 있는 항목 목록")
        private List<String> quickChecks;

        @JsonProperty("deep_checks")
        @Schema(description = "추가로 심층 확인할 항목 목록")
        private List<String> deepChecks;

        @Schema(description = "관련 로그 라인 참조")
        private List<Citation> citations;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "로그 라인 참조")
    public static class Citation {

        @Schema(description = "시작 줄 번호", example = "120")
        private Integer startLine;

        @Schema(description = "끝 줄 번호", example = "128")
        private Integer endLine;
    }
}
