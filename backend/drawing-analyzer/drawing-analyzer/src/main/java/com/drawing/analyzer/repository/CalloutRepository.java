package com.drawing.analyzer.repository;
import com.drawing.analyzer.model.Callout;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface CalloutRepository extends JpaRepository<Callout, Long> {
    List<Callout> findByDrawingId(Long drawingId);
}