package com.example.loganalyzer.controller;

import com.example.loganalyzer.dto.AnalysisResultResponse;
import com.example.loganalyzer.dto.AnalyzeRequest;
import com.example.loganalyzer.dto.AnalyzeResponse;
import com.example.loganalyzer.dto.ErrorResponse;
import com.example.loganalyzer.dto.JobHistoryResponse;
import com.example.loganalyzer.service.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/analyze")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "로그 분석", description = "RAG 기반 로그 분석 API - 로그 제출, 결과 조회, 히스토리 조회")
public class AnalysisController {

  private final AnalysisService analysisService;

  @Operation(summary = "로그 분석 요청", description = "로그 원본 텍스트를 제출하면 비동기로 RAG 분석을 시작합니다. "
      + "즉시 jobId를 반환하며, 분석이 완료되면 GET /api/analyze/{jobId}로 결과를 조회할 수 있습니다.")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "분석 작업이 정상적으로 제출됨", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AnalyzeResponse.class), examples = @ExampleObject(value = """
          {
            "jobId": "550e8400-e29b-41d4-a716-446655440000"
          }
          """))),
      @ApiResponse(responseCode = "400", description = "요청 값이 유효하지 않음 (rawText 누락 등)", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class), examples = @ExampleObject(value = """
          {
            "status": 400,
            "message": "rawText: rawText는 필수입니다.",
            "timestamp": "2024-01-15T10:30:00"
          }
          """))),
      @ApiResponse(responseCode = "500", description = "서버 내부 오류", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class), examples = @ExampleObject(value = """
          {
            "status": 500,
            "message": "서버 내부 오류가 발생했습니다.",
            "timestamp": "2024-01-15T10:30:00"
          }
          """)))
  })
  @PostMapping
  public ResponseEntity<AnalyzeResponse> submitAnalysis(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "분석할 로그 원본 텍스트", required = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AnalyzeRequest.class), examples = @ExampleObject(value = """
          {
            "title": "프로덕션 서버 장애 로그",
            "rawText": "2024-01-15 10:23:45 ERROR [main] c.e.service.UserService - Failed to get DB connection\\njava.sql.SQLException: Cannot get a connection, pool error Timeout waiting for idle object\\n2024-01-15 10:24:03 WARN [http-nio-8080-exec-3] c.e.config.HikariMonitor - Active connections: 50/50, Pending: 23"
          }
          """))) @Valid @RequestBody AnalyzeRequest request) {
    log.info("분석 요청 수신 - title: {}", request.getTitle());
    AnalyzeResponse response = analysisService.submitAnalysis(request);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "분석 결과 조회", description = "jobId로 분석 결과를 조회합니다. "
      + "status가 COMPLETED이면 summary와 top_causes가 포함됩니다. "
      + "PROCESSING이면 아직 분석 중이므로 잠시 후 재시도해주세요.")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "분석 결과 (COMPLETED/PROCESSING/PENDING/FAILED)", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AnalysisResultResponse.class), examples = {
          @ExampleObject(name = "completed", summary = "분석 완료", value = """
              {
                "jobId": "550e8400-e29b-41d4-a716-446655440000",
                "status": "COMPLETED",
                "summary": "DB 커넥션 풀이 고갈되어 전체 서비스가 중단된 장애입니다.",
                "top_causes": [
                  {
                    "title": "DB Connection Pool 고갈",
                    "probability": 0.85,
                    "why": ["HikariCP 커넥션 풀(50개)이 모두 사용 중이며 23개의 대기 요청이 쌓여 있음"],
                    "quick_checks": ["현재 DB 커넥션 수 확인: SELECT count(*) FROM pg_stat_activity"],
                    "deep_checks": ["슬로우 쿼리 확인: pg_stat_statements"],
                    "citations": [{"startLine": 3, "endLine": 6}]
                  }
                ]
              }
              """),
          @ExampleObject(name = "processing", summary = "분석 진행 중", value = """
              {
                "jobId": "550e8400-e29b-41d4-a716-446655440000",
                "status": "PROCESSING",
                "summary": null,
                "top_causes": null
              }
              """)
      })),
      @ApiResponse(responseCode = "400", description = "유효하지 않은 jobId 형식", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class))),
      @ApiResponse(responseCode = "500", description = "서버 내부 오류", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
  })
  @GetMapping("/{jobId}")
  public ResponseEntity<AnalysisResultResponse> getResult(
      @Parameter(description = "분석 작업 ID (UUID)", example = "550e8400-e29b-41d4-a716-446655440000", required = true) @PathVariable String jobId) {
    log.info("결과 조회 요청 - jobId: {}", jobId);
    AnalysisResultResponse response = analysisService.getResult(UUID.fromString(jobId));
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "분석 히스토리 조회", description = "이전에 제출한 모든 분석 작업의 목록을 최신순으로 조회합니다.")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "분석 히스토리 목록", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = JobHistoryResponse.class), examples = @ExampleObject(value = """
          [
            {
              "jobId": "550e8400-e29b-41d4-a716-446655440000",
              "title": "프로덕션 서버 장애 로그",
              "status": "COMPLETED",
              "createdAt": "2024-01-15T10:30:00"
            },
            {
              "jobId": "660f9500-f39c-52e5-b827-557766550000",
              "title": "OOM 에러 로그",
              "status": "PROCESSING",
              "createdAt": "2024-01-15T11:00:00"
            }
          ]
          """)))
  })
  @GetMapping
  public ResponseEntity<List<JobHistoryResponse>> getHistory() {
    log.info("히스토리 조회 요청");
    List<JobHistoryResponse> history = analysisService.getHistory();
    return ResponseEntity.ok(history);
  }

  @Operation(summary = "분석 히스토리 페이징 조회", description = "이전에 제출한 분석 작업을 페이징으로 조회합니다.")
  @ApiResponses({
      @ApiResponse(responseCode = "200", description = "페이징된 분석 히스토리")
  })
  @GetMapping("/history")
  public ResponseEntity<org.springframework.data.domain.Page<JobHistoryResponse>> getHistoryPaged(
      @Parameter(description = "페이지 번호 (0부터 시작)", example = "0") @RequestParam(defaultValue = "0") int page,
      @Parameter(description = "페이지 크기", example = "20") @RequestParam(defaultValue = "20") int size) {
    log.info("페이징 히스토리 조회 요청 - page: {}, size: {}", page, size);
    return ResponseEntity.ok(analysisService.getHistoryPaged(page, size));
  }
}
