package com.example.loganalyzer.repository;

import com.example.loganalyzer.domain.LogLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface LogLineRepository extends JpaRepository<LogLine, Long> {

    List<LogLine> findByJobIdOrderByLineNoAsc(UUID jobId);
}
