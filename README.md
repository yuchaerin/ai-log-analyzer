# AI 로그 분석기 (Log Analyzer) MVP

Spring Boot 기반의 AI 로그 분석 서비스입니다.  
RAG(Retrieval Augmented Generation) 방식으로 로그의 원인 분석과 해결 가이드를 제공하며, Gemini 스타일의 채팅 UI를 통해 손쉽게 사용할 수 있습니다.

## 기술 스택

| 항목 | 기술 |
|------|------|
| 언어 | Java 17+ |
| 프레임워크 | Spring Boot 3.3 |
| 빌드 | Gradle 8.x |
| DB | PostgreSQL + pgvector |
| LLM | OpenAI API (GPT-4o) |
| Embedding | OpenAI text-embedding-ada-002 |
| API 문서 | Swagger (springdoc-openapi) |
| 프론트엔드 | HTML / CSS / JavaScript (Gemini 스타일 채팅 UI) |

---

## 사전 요구사항

### 1. PostgreSQL + pgvector (Docker Compose 권장)

Docker가 설치되어 있다면 한 줄로 DB를 띄울 수 있습니다:

```bash
docker compose up -d
```

이 명령으로 아래가 자동으로 완료됩니다:
- PostgreSQL 16 + pgvector 컨테이너 실행
- `log_analyzer` 데이터베이스 생성
- `schema.sql` DDL 자동 실행 (테이블 + pgvector extension)

> **포트**: `localhost:5432` / **계정**: `postgres` / `postgres`

컨테이너 관리:

```bash
# 상태 확인
docker ps

# 로그 확인
docker compose logs -f postgres

# 중지
docker compose down

# 데이터 포함 완전 삭제
docker compose down -v
```

<details>
<summary><strong>수동 설치 (Docker 없이)</strong></summary>

#### PostgreSQL 설치

```bash
# Ubuntu/Debian
sudo apt-get install postgresql postgresql-contrib

# macOS
brew install postgresql@16

# Windows
choco install postgresql
```

#### pgvector 설치

```bash
# Ubuntu/Debian
sudo apt-get install postgresql-16-pgvector

# macOS
brew install pgvector
```

#### DB 및 테이블 생성

```bash
psql -U postgres -c "CREATE DATABASE log_analyzer;"
psql -U postgres -d log_analyzer -f src/main/resources/schema.sql
```

</details>

### 2. OpenAI API 키 설정

```bash
# 환경 변수로 설정 (권장)
export OPENAI_API_KEY=sk-your-api-key-here

# Windows PowerShell
$env:OPENAI_API_KEY="sk-your-api-key-here"

# 또는 application.yml에서 직접 설정
# openai.api-key: sk-your-api-key-here
```

---

## 실행 방법

```bash
# Gradle Wrapper로 실행
./gradlew bootRun

# Windows
gradlew.bat bootRun

# 또는 JAR 빌드 후 실행
./gradlew build
java -jar build/libs/ai-log-analyzer-0.0.1-SNAPSHOT.jar
```

서버가 `http://localhost:8080`에서 실행됩니다.

---

## 웹 UI

서버 실행 후 `http://localhost:8080`으로 접속하면 **Gemini 스타일 채팅 UI**를 사용할 수 있습니다.

| 다크 모드 | 라이트 모드 |
|-----------|------------|
| ![다크 모드](docs/images/chat-dark.png) | ![라이트 모드](docs/images/chat-light.png) |

### 주요 기능

- 🗨️ **채팅 형태 분석** — 제목 + 로그를 입력하면 AI가 원인을 분석하고 결과를 채팅으로 표시
- 📂 **히스토리 사이드바** — 왼쪽에 이전 분석 목록이 쌓이며, 클릭하면 해당 분석 결과를 다시 볼 수 있음
- 📄 **페이징** — 히스토리가 많아도 "더 보기" 버튼으로 페이지 단위로 로드하여 성능 유지
- 🌙☀️ **다크/라이트 테마** — 우측 하단 토글 버튼으로 테마 전환 (설정이 localStorage에 저장)
- 💡 **예제 칩** — 웰컴 화면에서 OOM, DB 커넥션 풀, 타임아웃 등 예제 클릭으로 빠른 테스트

---

## Swagger UI (API 문서)

서버 실행 후 아래 URL로 Swagger UI에 접속할 수 있습니다:

| 항목 | URL |
|------|-----|
| **Swagger UI** | http://localhost:8080/swagger-ui.html |
| **OpenAPI JSON** | http://localhost:8080/v3/api-docs |

Swagger UI에서 모든 API를 테스트할 수 있으며, 요청/응답 예시가 포함되어 있습니다.

---

## API 사용법

### 1️⃣ 로그 분석 요청

```bash
curl -X POST http://localhost:8080/api/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "title": "프로덕션 서버 장애 로그",
    "rawText": "2024-01-15 10:23:45.123 INFO  [main] o.s.b.w.embedded.tomcat.TomcatWebServer - Tomcat started on port 8080\n2024-01-15 10:24:01.456 ERROR [http-nio-8080-exec-1] c.e.service.UserService - Failed to get DB connection\njava.sql.SQLException: Cannot get a connection, pool error Timeout waiting for idle object\n\tat org.apache.commons.dbcp2.BasicDataSource.getConnection(BasicDataSource.java:1543)\nCaused by: java.util.NoSuchElementException: Timeout waiting for idle object\n2024-01-15 10:24:03.012 WARN  [http-nio-8080-exec-3] c.e.config.HikariMonitor - Active connections: 50/50, Pending: 23\n2024-01-15 10:24:10.567 FATAL [main] c.e.health.HealthChecker - System health check FAILED: DB connection pool exhausted"
  }'
```

**응답:**

```json
{
  "jobId": "550e8400-e29b-41d4-a716-446655440000"
}
```

### 2️⃣ 분석 결과 조회

```bash
curl http://localhost:8080/api/analyze/550e8400-e29b-41d4-a716-446655440000
```

**응답 예시 (status=COMPLETED):**

```json
{
  "jobId": "550e8400-e29b-41d4-a716-446655440000",
  "title": "프로덕션 서버 장애 로그",
  "rawText": "2024-01-15 10:24:01.456 ERROR ...",
  "status": "COMPLETED",
  "summary": "DB 커넥션 풀이 고갈되어 전체 서비스가 중단된 장애입니다.",
  "top_causes": [
    {
      "title": "DB Connection Pool 고갈",
      "probability": 0.85,
      "why": ["HikariCP 커넥션 풀(50개)이 모두 사용 중"],
      "quick_checks": ["SELECT count(*) FROM pg_stat_activity"],
      "deep_checks": ["슬로우 쿼리 확인: pg_stat_statements"],
      "citations": [{ "startLine": 3, "endLine": 6 }]
    }
  ]
}
```

### 3️⃣ 분석 히스토리 조회

```bash
curl http://localhost:8080/api/analyze
```

**응답:**

```json
[
  {
    "jobId": "550e8400-e29b-41d4-a716-446655440000",
    "title": "프로덕션 서버 장애 로그",
    "status": "COMPLETED",
    "createdAt": "2024-01-15T10:30:00"
  }
]
```

### 4️⃣ 분석 히스토리 페이징 조회

```bash
curl "http://localhost:8080/api/analyze/history?page=0&size=20"
```

**응답:**

```json
{
  "content": [
    {
      "jobId": "550e8400-e29b-41d4-a716-446655440000",
      "title": "프로덕션 서버 장애 로그",
      "status": "COMPLETED",
      "createdAt": "2024-01-15T10:30:00"
    }
  ],
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

---

## 프로젝트 구조

```
src/main/
├── java/com/example/loganalyzer/
│   ├── LogAnalyzerApplication.java          # 메인 클래스
│   ├── config/
│   │   ├── AsyncConfig.java                 # 비동기 처리 설정
│   │   ├── OpenApiConfig.java              # Swagger/OpenAPI 설정
│   │   └── WebClientConfig.java             # WebClient 설정
│   ├── controller/
│   │   ├── AnalysisController.java          # REST API (Swagger 어노테이션 포함)
│   │   └── GlobalExceptionHandler.java      # 글로벌 예외 처리기
│   ├── service/
│   │   └── AnalysisService.java             # 분석 비즈니스 로직
│   ├── domain/
│   │   ├── AnalysisJob.java                 # 분석 작업 엔티티
│   │   ├── LogLine.java                     # 로그 라인 엔티티
│   │   ├── LogChunk.java                    # 로그 청크 엔티티 (pgvector)
│   │   ├── AnalysisResult.java              # 분석 결과 엔티티
│   │   └── JobStatus.java                   # 작업 상태 enum
│   ├── repository/
│   │   ├── AnalysisJobRepository.java       # 페이징 지원
│   │   ├── LogLineRepository.java
│   │   ├── LogChunkRepository.java          # pgvector similarity search + vector INSERT
│   │   └── AnalysisResultRepository.java
│   ├── dto/
│   │   ├── AnalyzeRequest.java              # @Schema 문서화
│   │   ├── AnalyzeResponse.java             # @Schema 문서화
│   │   ├── AnalysisResultResponse.java      # @Schema 문서화 (title, rawText 포함)
│   │   ├── JobHistoryResponse.java          # @Schema 문서화
│   │   └── ErrorResponse.java               # 에러 응답 DTO
│   └── rag/
│       ├── LogRagAnalyzer.java              # RAG 파이프라인 (Orchestrator)
│       ├── LogIngestionDomainService.java   # 로그 색인 도메인 서비스
│       ├── RagRetrievalDomainService.java   # RAG 검색 도메인 서비스
│       ├── LlmAnalysisDomainService.java    # LLM 분석 도메인 서비스
│       ├── LogStorageService.java           # DB 처리 캡슐화 서비스
│       ├── dto/
│       │   └── RagContext.java              # RAG 검색 컨텍스트 데이터
│       ├── chunk/
│       │   ├── ChunkInfo.java
│       │   └── LogChunker.java              # 30줄/5줄 overlap 청킹
│       ├── embedding/
│       │   ├── EmbeddingService.java        # 인터페이스
│       │   └── OpenAiEmbeddingService.java  # OpenAI 구현체
│       └── llm/
│           ├── LlmService.java              # 인터페이스
│           └── OpenAiLlmService.java        # OpenAI 구현체
└── resources/
    ├── application.yml                      # 설정 파일
    ├── schema.sql                           # DDL (pgvector extension 포함)
    └── static/                              # 프론트엔드 (Gemini 스타일 UI)
        ├── index.html                       # 메인 HTML
        ├── css/style.css                    # 다크/라이트 테마 스타일
        └── js/app.js                        # API 연동 및 UI 로직
```

### 아키텍처 주요 변경점 (RAG 파이프라인 리팩토링)
성능과 유지보수성을 위해 `LogRagAnalyzer`의 역할이 Orchestrator 기반의 3단계 도메인 서비스로 분리되었습니다.
1. **Ingestion (`LogIngestionDomainService`)**: 원본 텍스트 파싱 $\rightarrow$ 청크 분할 $\rightarrow$ 텍스트 임베딩 $\rightarrow$ Vector DB 색인 (멱등성 보장)
2. **Retrieval (`RagRetrievalDomainService`)**: 에러 핵심 문장 추출 $\rightarrow$ Vector Search 쿼리 생성 $\rightarrow$ 유사도 높은 로그 컨텍스트(`RagContext`) 수집
3. **Analysis (`LlmAnalysisDomainService`)**: 최적화된 내부 프롬프트 조립 $\rightarrow$ LLM(GPT) 분석 요청 $\rightarrow$ JSON 응답 스키마 강력 검증 및 정규화

---

## Ollama로 교체하는 방법

`EmbeddingService`와 `LlmService` 인터페이스의 새 구현체를 만들면 됩니다:

```java
@Service
@ConditionalOnProperty(name = "llm.provider", havingValue = "ollama")
public class OllamaLlmService implements LlmService {
    // Ollama API 호출 구현
}
```

`application.yml`에서 provider를 전환합니다:

```yaml
llm:
  provider: ollama  # openai → ollama
```

---

## 라이선스

MIT License
