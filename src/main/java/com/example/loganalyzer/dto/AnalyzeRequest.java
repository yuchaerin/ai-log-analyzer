package com.example.loganalyzer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "로그 분석 요청")
public class AnalyzeRequest {

    @Schema(description = "분석 제목 (선택사항)", example = "프로덕션 서버 장애 로그", nullable = true)
    private String title;

    @NotBlank(message = "rawText는 필수입니다.")
    @Schema(description = "분석할 전체 로그 텍스트 (필수)", example = "2024-01-15 10:23:45 ERROR [main] c.e.service.UserService - Failed to get DB connection\njava.sql.SQLException: Cannot get a connection, pool error Timeout waiting for idle object", requiredMode = Schema.RequiredMode.REQUIRED)
    private String rawText;
}
