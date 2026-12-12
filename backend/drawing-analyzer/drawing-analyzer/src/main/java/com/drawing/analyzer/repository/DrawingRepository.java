package com.drawing.analyzer.repository;
import com.drawing.analyzer.model.Drawing;
import org.springframework.data.jpa.repository.JpaRepository;
public interface DrawingRepository extends JpaRepository<Drawing, Long> {}