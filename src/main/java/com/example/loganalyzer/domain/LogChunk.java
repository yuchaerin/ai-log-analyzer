package com.example.loganalyzer.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "log_chunk")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LogChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id", nullable = false)
    private AnalysisJob job;

    @Column(name = "start_line", nullable = false)
    private Integer startLine;

    @Column(name = "end_line", nullable = false)
    private Integer endLine;

    @Column(name = "text", columnDefinition = "TEXT")
    private String text;

    /**
     * embedding 벡터를 String 형태로 저장.
     * pgvector의 vector 타입은 JPA에서 직접 매핑하기 어려우므로
     * native query를 통해 캐스팅하여 사용합니다.
     * 형식: "[0.1, 0.2, ..., 0.n]"
     */
    @Column(name = "embedding", columnDefinition = "vector(1536)")
    private String embedding;
}
