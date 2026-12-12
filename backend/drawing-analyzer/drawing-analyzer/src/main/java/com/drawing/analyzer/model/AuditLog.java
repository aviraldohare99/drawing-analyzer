package com.drawing.analyzer.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.Instant;

@Entity
@Table(name = "audit_logs")
@Data
public class AuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long drawingId;
    private Long entityId;
    private String entityType; // BOM_ITEM, TITLE_BLOCK
    private String fieldName;
    private String oldValue;
    private String newValue;
    private String editedBy;
    private Instant editedAt = Instant.now();
}