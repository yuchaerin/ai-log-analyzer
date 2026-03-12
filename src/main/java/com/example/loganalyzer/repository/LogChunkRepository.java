package com.example.loganalyzer.repository;

import com.example.loganalyzer.domain.LogChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface LogChunkRepository extends JpaRepository<LogChunk, Long> {

        List<LogChunk> findByJobIdOrderByStartLineAsc(UUID jobId);

        /**
         * embedding을 vector 타입으로 캐스팅하여 INSERT합니다.
         * JPA save()는 String을 varchar로 전달하므로 vector 컬럼에 직접 저장할 수 없습니다.
         */
        @Modifying
        @Query(value = """
                        INSERT INTO log_chunk (job_id, start_line, end_line, text, embedding)
                        VALUES (:jobId, :startLine, :endLine, :text, CAST(:embedding AS vector))
                        """, nativeQuery = true)
        void insertWithVector(
                        @Param("jobId") UUID jobId,
                        @Param("startLine") int startLine,
                        @Param("endLine") int endLine,
                        @Param("text") String text,
                        @Param("embedding") String embedding);

        /**
         * pgvector cosine similarity 검색.
         * cosine distance 연산자: <=>
         */
        @Query(value = """
                        SELECT lc.* FROM log_chunk lc
                        WHERE lc.job_id = :jobId
                        AND lc.embedding IS NOT NULL
                        ORDER BY lc.embedding <=> CAST(:queryEmbedding AS vector(1536))
                        LIMIT :topK
                        """, nativeQuery = true)
        List<LogChunk> findSimilarChunks(
                        @Param("jobId") UUID jobId,
                        @Param("queryEmbedding") String queryEmbedding,
                        @Param("topK") int topK);
}
