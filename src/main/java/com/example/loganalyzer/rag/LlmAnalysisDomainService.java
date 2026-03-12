package com.example.loganalyzer.rag;

import com.example.loganalyzer.domain.AnalysisJob;
import com.example.loganalyzer.domain.LogChunk;
import com.example.loganalyzer.rag.dto.RagContext;
import com.example.loganalyzer.rag.llm.LlmService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 언어 모델(LLM)을 활용한 분석 수행 도메인을 전담합니다.
 * 주어진 컨텍스트(RagContext)를 프롬프트로 가공하여 통신하고, 결과를 정규화·검증합니다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LlmAnalysisDomainService {

    private final LlmService llmService;
    private final ObjectMapper objectMapper;

    /**
     * 추출된 RAG 검색 컨텍스트를 활용하여 LLM 서버에 장애 원인 분석을 위임합니다.
     * 부분 성공 방지 및 완전한 응답 구성을 위해 JSON 정규화를 수행합니다.
     *
     * @param context 프롬프트에 제공할 에러 정보 및 RAG 청크 정보
     * @param job     현재 처리 중인 작업의 메타 정보를 추적하기 위해 사용
     * @return 검증 및 정제 처리된 JSON 구조의 분석 최종 결과 문자열
     */
    public String analyzeError(RagContext context, AnalysisJob job) {
        log.info("[Job {}] Step 6: 프롬프트 조립 기반 LLM 분석 요청 시작", job.getId());
        
        String systemPrompt = buildSystemPrompt();
        String userPrompt = buildUserPrompt(context.errorContext(), context.relevantChunks());

        log.debug("[Job {}] LLM 서비스 호출 (외부 망 통신 대기 중...)", job.getId());
        String llmResponse = llmService.chat(systemPrompt, userPrompt);
        
        log.info("[Job {}] Step 7: LLM 응답 도착 완료. JSON 검증(Validation) 및 정규화(Canonicalize) 수행 시작", job.getId());
        return validateAndCanonicalizeJson(llmResponse);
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
            sb.append("\n--- [Line ")
                    .append(chunk.getStartLine())
                    .append(" ~ ")
                    .append(chunk.getEndLine())
                    .append("] ---\n")
                    .append(chunk.getText())
                    .append("\n");
        }

        sb.append("\n위 로그를 분석하여 장애 원인과 해결 방법을 JSON 형식으로 제공해주세요.");
        return sb.toString();
    }

    /**
     * LLM 응답에서 마크다운 포맷팅 (```json 등) 요소를 제거하고 순수 JSON 문자열만 추출합니다.
     */
    private String cleanJsonResponse(String response) {
        String cleaned = response == null ? "" : response.trim();

        if (cleaned.startsWith("```")) {
            int start = cleaned.indexOf('\n');
            int end = cleaned.lastIndexOf("```");
            if (start != -1 && end > start) {
                cleaned = cleaned.substring(start + 1, end).trim();
            }
        }

        return cleaned;
    }

    /**
     * LLM의 응답 JSON이 사전에 약속한 스키마 구조와 필드명, 조건을 포함하는지 강력히 검사합니다.
     */
    private String validateAndCanonicalizeJson(String response) {
        String cleaned = cleanJsonResponse(response);

        try {
            JsonNode root = objectMapper.readTree(cleaned);
            if (!root.isObject()) {
                throw new IllegalStateException("LLM 응답 스키마 오류: 루트 객체는 JSON이어야 합니다");
            }

            JsonNode summary = root.get("summary");
            if (summary == null || !summary.isTextual() || summary.asText().isBlank()) {
                throw new IllegalStateException("LLM 응답 누락: summary 필드가 비정상적입니다. 응답을 폐기합니다.");
            }

            JsonNode topCauses = root.get("top_causes");
            if (topCauses == null || !topCauses.isArray() || topCauses.isEmpty()) {
                throw new IllegalStateException("LLM 응답 누락: top_causes 필드가 없거나 비어 있습니다.");
            }

            double probabilitySum = 0.0;
            for (JsonNode cause : topCauses) {
                requireText(cause, "title");
                double probability = requireProbability(cause, "probability");
                probabilitySum += probability;
                requireStringArray(cause, "why");
                requireStringArray(cause, "quick_checks");
                requireStringArray(cause, "deep_checks");
                requireCitations(cause, "citations");
            }

            // 부동소수점 허용치 (epsilon) 적용: 1.000001
            if (probabilitySum > 1.000001d) {
                throw new IllegalStateException("LLM 응답 조건 위반: 확률(probability)의 총합은 1.0 이하여야 합니다.");
            }

            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("LLM이 유효하지 않은 형태의 JSON을 반환했습니다. 파싱에 실패하였습니다.", e);
        }
    }

    private void requireText(JsonNode node, String fieldName) {
        JsonNode field = node.get(fieldName);
        if (field == null || !field.isTextual() || field.asText().isBlank()) {
            throw new IllegalStateException("검증 실패: 이 필드가 누락되었거나 유효하지 않습니다: " + fieldName);
        }
    }

    private double requireProbability(JsonNode node, String fieldName) {
        JsonNode field = node.get(fieldName);
        if (field == null || !field.isNumber()) {
            throw new IllegalStateException("검증 실패: 숫자 기반 필드가 누락되었거나 유효하지 않습니다: " + fieldName);
        }
        double value = field.asDouble();
        if (value < 0.0d || value > 1.0d) {
            throw new IllegalStateException("검증 실패: probability는 0과 1 사이어야 합니다 (비정상 값: " + value + ")");
        }
        return value;
    }

    private void requireStringArray(JsonNode node, String fieldName) {
        JsonNode field = node.get(fieldName);
        if (field == null || !field.isArray()) {
            throw new IllegalStateException("검증 실패: 배열 필드가 누락되었습니다: " + fieldName);
        }
        for (JsonNode item : field) {
            if (!item.isTextual() || item.asText().isBlank()) {
                throw new IllegalStateException("검증 실패: 해당 필드의 배열 내 문자열 항목이 유효하지 않습니다: " + fieldName);
            }
        }
    }

    private void requireCitations(JsonNode node, String fieldName) {
        JsonNode field = node.get(fieldName);
        if (field == null || !field.isArray()) {
            throw new IllegalStateException("검증 실패: 배열 필드가 누락되었습니다: " + fieldName);
        }

        for (JsonNode citation : field) {
            JsonNode startLine = citation.get("startLine");
            JsonNode endLine = citation.get("endLine");
            if (startLine == null || !startLine.canConvertToInt()) {
                throw new IllegalStateException("검증 실패: citations.startLine이 유효하지 않습니다");
            }
            if (endLine == null || !endLine.canConvertToInt()) {
                throw new IllegalStateException("검증 실패: citations.endLine이 유효하지 않습니다");
            }
            if (startLine.asInt() <= 0 || endLine.asInt() <= 0 || startLine.asInt() > endLine.asInt()) {
                throw new IllegalStateException("검증 실패: citations 줄 번호 범위의 인덱스가 논리적으로 맞지 않습니다");
            }
        }
    }
}
