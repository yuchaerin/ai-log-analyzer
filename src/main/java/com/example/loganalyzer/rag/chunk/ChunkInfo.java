package com.example.loganalyzer.rag.chunk;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ChunkInfo {
    private int startLine;
    private int endLine;
    private String text;
}
