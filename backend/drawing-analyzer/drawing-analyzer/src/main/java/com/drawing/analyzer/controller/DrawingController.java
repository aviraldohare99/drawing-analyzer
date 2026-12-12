package com.drawing.analyzer.controller;

import com.drawing.analyzer.dto.*;
import com.drawing.analyzer.model.*;
import com.drawing.analyzer.repository.*;
import com.drawing.analyzer.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DrawingController {

    private final DrawingService drawingService;
    private final DiffService diffService;
    private final DrawingRepository drawingRepo;
    private final ExtractionJobRepository jobRepo;

    @PostMapping("/drawings/upload")
    public ResponseEntity<ExtractionJob> upload(@RequestParam("file") MultipartFile file) throws Exception {
        ExtractionJob job = drawingService.uploadAndQueue(file);
        drawingService.processExtractionAsync(job.getId());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(job);
    }

    @GetMapping("/jobs/{jobId}")
    public ExtractionJob getJob(@PathVariable String jobId) {
        return jobRepo.findById(jobId).orElseThrow();
    }

    @GetMapping("/drawings")
    public List<Drawing> listDrawings() {
        return drawingRepo.findAll();
    }

    @GetMapping("/drawings/{id}")
    public DrawingResponse getDrawing(@PathVariable Long id) {
        return drawingService.getDrawingDetails(id);
    }

    @GetMapping("/drawings/{id}/image")
    public ResponseEntity<Resource> getDrawingImage(@PathVariable Long id) {
        Drawing d = drawingRepo.findById(id).orElseThrow();
        Resource resource = new FileSystemResource(d.getFilePath());
        MediaType type = d.getContentType() != null ? MediaType.parseMediaType(d.getContentType()) : MediaType.IMAGE_PNG;
        return ResponseEntity.ok().contentType(type).body(resource);
    }

    @PatchMapping("/bom/{itemId}")
    public BomItem updateBom(@PathVariable Long itemId, @RequestBody BomUpdateRequest req) {
        return drawingService.updateBomItem(itemId, req);
    }

    @PostMapping("/diff")
    public DiffResponse diff(@RequestBody DiffRequest req) throws Exception {
        return diffService.compareRevisions(req.revADrawingId(), req.revBDrawingId());
    }
}