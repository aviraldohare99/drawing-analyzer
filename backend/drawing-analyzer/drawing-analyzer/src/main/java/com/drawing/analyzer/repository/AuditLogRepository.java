package com.drawing.analyzer.repository;
import com.drawing.analyzer.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findByDrawingIdOrderByEditedAtDesc(Long drawingId);
}