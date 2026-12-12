package com.drawing.analyzer.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.Instant;

@Entity
@Table(name = "drawings")
@Data
public class Drawing {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String fileName;
    private String filePath;
    private String contentType;
    private Integer imageWidth;
    private Integer imageHeight;

    // Title Block
    private String partNumber;
    private String revisionCode;
    private String material;
    private String scale;
    private String units;
    private String authorDate;

    private Instant createdAt = Instant.now();
}