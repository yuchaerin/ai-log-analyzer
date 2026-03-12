package com.example.loganalyzer.rag.chunk;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 로그 텍스트를 줄 단위로 분리한 후,
 * 지정된 크기(기본 30줄)와 오버랩(기본 5줄)으로 chunk를 생성합니다.
 */
@Component
public class LogChunker {

    private final int chunkSize;
    private final int overlap;

    public LogChunker(
            @Value("${rag.chunk.size:30}") int chunkSize,
            @Value("${rag.chunk.overlap:5}") int overlap) {
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    /**
     * 전체 로그 텍스트를 줄 단위로 분리합니다.
     */
    public List<String> splitLines(String rawText) {
        if (rawText == null || rawText.isEmpty()) {
            return List.of();
        }
        return List.of(rawText.split("\r?\n", -1));
    }

    /**
     * 줄 목록을 chunk로 분리합니다.
     * 각 chunk는 startLine(1-based), endLine(1-based), text를 포함합니다.
     */
    public List<ChunkInfo> createChunks(List<String> lines) {
        List<ChunkInfo> chunks = new ArrayList<>();

        if (lines == null || lines.isEmpty()) {
            return chunks;
        }

        int totalLines = lines.size();
        int step = chunkSize - overlap;

        for (int i = 0; i < totalLines; i += step) {
            int start = i;
            int end = Math.min(i + chunkSize, totalLines);

            List<String> chunkLines = lines.subList(start, end);
            String chunkText = String.join("\n", chunkLines);

            // 1-based line numbering
            chunks.add(new ChunkInfo(start + 1, end, chunkText));

            // 마지막 줄에 도달하면 종료
            if (end >= totalLines) {
                break;
            }
        }

        return chunks;
    }
}
