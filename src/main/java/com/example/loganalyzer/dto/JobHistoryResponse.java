package com.example.loganalyzer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "분석 히스토리 항목")
public class JobHistoryResponse {

    @Schema(description = "분석 작업 ID", example = "550e8400-e29b-41d4-a716-446655440000")
    private String jobId;

    @Schema(description = "분석 제목", example = "프로덕션 서버 장애 로그", nullable = true)
    private String title;

    @Schema(description = "분석 상태", example = "COMPLETED")
    private String status;

    @Schema(description = "생성 시각", example = "2024-01-15T10:30:00")
    private LocalDateTime createdAt;
}
