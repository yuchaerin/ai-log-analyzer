package com.example.loganalyzer.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "log_line")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LogLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id", nullable = false)
    private AnalysisJob job;

    @Column(name = "line_no", nullable = false)
    private Integer lineNo;

    @Column(name = "text", columnDefinition = "TEXT")
    private String text;
}
