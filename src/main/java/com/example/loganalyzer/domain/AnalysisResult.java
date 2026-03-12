package com.example.loganalyzer.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "analysis_result")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalysisResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id", nullable = false, unique = true)
    private AnalysisJob job;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;
}
