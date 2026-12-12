package com.drawing.analyzer.repository;
import com.drawing.analyzer.model.BomItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface BomItemRepository extends JpaRepository<BomItem, Long> {
    List<BomItem> findByDrawingIdOrderByItemNumberAsc(Long drawingId);
}