package com.example.loganalyzer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "로그 분석 제출 응답")
public class AnalyzeResponse {

    @Schema(description = "생성된 분석 작업 ID (UUID)", example = "550e8400-e29b-41d4-a716-446655440000")
    private String jobId;
}
