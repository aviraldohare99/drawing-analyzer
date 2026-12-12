package com.drawing.analyzer.repository;
import com.drawing.analyzer.model.ExtractionJob;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ExtractionJobRepository extends JpaRepository<ExtractionJob, String> {}