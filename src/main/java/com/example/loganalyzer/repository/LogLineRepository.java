package com.example.loganalyzer.repository;

import com.example.loganalyzer.domain.LogLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface LogLineRepository extends JpaRepository<LogLine, Long> {

    /**
     * 특정 작업(jobId)의 모든 로그 라인을 줄 번호 오름차순으로 조회합니다.
     */
    List<LogLine> findByJobIdOrderByLineNoAsc(UUID jobId);

    /**
     * 특정 작업(jobId)과 연관된 모든 로그 라인을 삭제합니다.
     */
    void deleteByJobId(UUID jobId);
}
