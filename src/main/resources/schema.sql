-- ============================================
-- AI Log Analyzer - PostgreSQL DDL
-- pgvector extension 필요
-- ============================================

-- 1. pgvector 확장 설치
CREATE EXTENSION IF NOT EXISTS vector;

-- 2. analysis_job 테이블
CREATE TABLE IF NOT EXISTS analysis_job (
    id          UUID PRIMARY KEY,
    title       VARCHAR(500),
    raw_text    TEXT,
    created_at  TIMESTAMP NOT NULL DEFAULT now(),
    status      VARCHAR(20) NOT NULL DEFAULT 'PENDING'
);

CREATE INDEX idx_analysis_job_created_at ON analysis_job(created_at DESC);
CREATE INDEX idx_analysis_job_status ON analysis_job(status);

-- 3. log_line 테이블
CREATE TABLE IF NOT EXISTS log_line (
    id      BIGSERIAL PRIMARY KEY,
    job_id  UUID NOT NULL REFERENCES analysis_job(id) ON DELETE CASCADE,
    line_no INTEGER NOT NULL,
    text    TEXT
);

CREATE INDEX idx_log_line_job_id ON log_line(job_id);

-- 4. log_chunk 테이블 (pgvector embedding 포함)
CREATE TABLE IF NOT EXISTS log_chunk (
    id          BIGSERIAL PRIMARY KEY,
    job_id      UUID NOT NULL REFERENCES analysis_job(id) ON DELETE CASCADE,
    start_line  INTEGER NOT NULL,
    end_line    INTEGER NOT NULL,
    text        TEXT,
    embedding   vector(1536)
);

CREATE INDEX idx_log_chunk_job_id ON log_chunk(job_id);

-- HNSW 인덱스 (cosine similarity 검색 최적화)
-- 데이터가 충분히 쌓인 후 생성을 권장합니다.
-- CREATE INDEX idx_log_chunk_embedding ON log_chunk
--     USING hnsw (embedding vector_cosine_ops);

-- 5. analysis_result 테이블
CREATE TABLE IF NOT EXISTS analysis_result (
    id          BIGSERIAL PRIMARY KEY,
    job_id      UUID NOT NULL UNIQUE REFERENCES analysis_job(id) ON DELETE CASCADE,
    summary     TEXT,
    result_json TEXT
);

CREATE INDEX idx_analysis_result_job_id ON analysis_result(job_id);
