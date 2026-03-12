package com.example.loganalyzer.repository;

import com.example.loganalyzer.domain.AnalysisJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AnalysisJobRepository extends JpaRepository<AnalysisJob, UUID> {

    List<AnalysisJob> findAllByOrderByCreatedAtDesc();

    Page<AnalysisJob> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
