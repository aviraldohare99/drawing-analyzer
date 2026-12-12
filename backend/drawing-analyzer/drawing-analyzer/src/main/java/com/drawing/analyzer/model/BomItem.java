package com.drawing.analyzer.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "bom_items")
@Data
public class BomItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long drawingId;
    private String itemNumber;
    private String parentItemNumber;
    private String partName;
    private Integer quantity;
    private String materialSpec;

    // Normalized 0-1000 coordinates
    private Integer bboxX;
    private Integer bboxY;
    private Integer bboxW;
    private Integer bboxH;
}