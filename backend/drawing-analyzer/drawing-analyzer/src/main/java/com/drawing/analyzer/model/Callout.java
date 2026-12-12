package com.drawing.analyzer.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "callouts")
@Data
public class Callout {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long drawingId;
    private String calloutType; // DIMENSION, TOLERANCE, NOTE
    private String textValue;

    private Integer bboxX;
    private Integer bboxY;
    private Integer bboxW;
    private Integer bboxH;
}