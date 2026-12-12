package com.drawing.analyzer.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.Instant;

@Entity
@Table(name = "extraction_jobs")
@Data
public class ExtractionJob {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    private Long drawingId;
    private String status; // PENDING, PROCESSING, COMPLETED, FAILED
    private Integer retryCount = 0;

    @Column(length = 1000)
    private String errorMessage;

    private Instant updatedAt = Instant.now();
}