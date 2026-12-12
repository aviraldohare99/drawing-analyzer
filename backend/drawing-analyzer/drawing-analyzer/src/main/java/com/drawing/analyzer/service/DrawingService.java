package com.drawing.analyzer.service;

import com.drawing.analyzer.dto.BomUpdateRequest;
import com.drawing.analyzer.dto.DrawingResponse;
import com.drawing.analyzer.model.AuditLog;
import com.drawing.analyzer.model.BomItem;
import com.drawing.analyzer.model.Callout;
import com.drawing.analyzer.model.Drawing;
import com.drawing.analyzer.model.ExtractionJob;
import com.drawing.analyzer.repository.AuditLogRepository;
import com.drawing.analyzer.repository.BomItemRepository;
import com.drawing.analyzer.repository.CalloutRepository;
import com.drawing.analyzer.repository.DrawingRepository;
import com.drawing.analyzer.repository.ExtractionJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DrawingService {

    private final DrawingRepository drawingRepo;
    private final ExtractionJobRepository jobRepo;
    private final BomItemRepository bomRepo;
    private final CalloutRepository calloutRepo;
    private final AuditLogRepository auditRepo;
    private final GeminiVisionService visionService;

    @Value("${app.upload-dir}")
    private String uploadDir;

    public ExtractionJob uploadAndQueue(MultipartFile file) throws Exception {
        Path dir = Paths.get(uploadDir);
        Files.createDirectories(dir);

        String storedName = UUID.randomUUID() + "_" + file.getOriginalFilename();
        Path target = dir.resolve(storedName);
        Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);

        BufferedImage img = ImageIO.read(target.toFile());

        Drawing drawing = new Drawing();
        drawing.setFileName(file.getOriginalFilename());
        drawing.setFilePath(target.toString());
        drawing.setContentType(file.getContentType());
        if (img != null) {
            drawing.setImageWidth(img.getWidth());
            drawing.setImageHeight(img.getHeight());
        }
        drawing = drawingRepo.save(drawing);

        ExtractionJob job = new ExtractionJob();
        job.setDrawingId(drawing.getId());
        job.setStatus("PENDING");
        return jobRepo.save(job);
    }

    @Async
    public void processExtractionAsync(String jobId) {
        ExtractionJob job = jobRepo.findById(jobId).orElseThrow();
        job.setStatus("PROCESSING");
        job.setUpdatedAt(Instant.now());
        jobRepo.save(job);

        try {
            Drawing drawing = drawingRepo.findById(job.getDrawingId()).orElseThrow();
            JsonNode result = visionService.extractDrawingMetadata(Path.of(drawing.getFilePath()), drawing.getContentType());

            // 1. Save Title Block
            JsonNode tb = result.path("titleBlock");
            drawing.setPartNumber(tb.path("partNumber").asString(""));
            drawing.setRevisionCode(tb.path("revisionCode").asString(""));
            drawing.setMaterial(tb.path("material").asString(""));
            drawing.setScale(tb.path("scale").asString(""));
            drawing.setUnits(tb.path("units").asString(""));
            drawing.setAuthorDate(tb.path("authorDate").asString(""));
            drawingRepo.save(drawing);

            // 2. Save BOM Items
            for (JsonNode node : result.path("bomItems")) {
                BomItem item = new BomItem();
                item.setDrawingId(drawing.getId());
                item.setItemNumber(node.path("itemNumber").asString(""));
                item.setParentItemNumber(node.path("parentItemNumber").isNull() ? null : node.path("parentItemNumber").asString());
                item.setPartName(node.path("partName").asString(""));
                item.setQuantity(node.path("quantity").asInt(1));
                item.setMaterialSpec(node.path("materialSpec").asString(""));
                JsonNode bbox = node.path("bbox");
                if (bbox.isArray() && bbox.size() == 4) {
                    item.setBboxX(bbox.get(0).asInt());
                    item.setBboxY(bbox.get(1).asInt());
                    item.setBboxW(bbox.get(2).asInt());
                    item.setBboxH(bbox.get(3).asInt());
                }
                bomRepo.save(item);
            }

            // 3. Save Callouts
            for (JsonNode node : result.path("callouts")) {
                Callout c = new Callout();
                c.setDrawingId(drawing.getId());
                c.setCalloutType(node.path("calloutType").asString("NOTE"));
                c.setTextValue(node.path("textValue").asString(""));
                JsonNode bbox = node.path("bbox");
                if (bbox.isArray() && bbox.size() == 4) {
                    c.setBboxX(bbox.get(0).asInt());
                    c.setBboxY(bbox.get(1).asInt());
                    c.setBboxW(bbox.get(2).asInt());
                    c.setBboxH(bbox.get(3).asInt());
                }
                calloutRepo.save(c);
            }

            job.setStatus("COMPLETED");
        } catch (Exception e) {
            job.setStatus("FAILED");
            job.setErrorMessage(e.getMessage());
        } finally {
            job.setUpdatedAt(Instant.now());
            jobRepo.save(job);
        }
    }

    public DrawingResponse getDrawingDetails(Long id) {
        Drawing d = drawingRepo.findById(id).orElseThrow();
        return new DrawingResponse(
                d,
                bomRepo.findByDrawingIdOrderByItemNumberAsc(id),
                calloutRepo.findByDrawingId(id),
                auditRepo.findByDrawingIdOrderByEditedAtDesc(id)
        );
    }

    public BomItem updateBomItem(Long itemId, BomUpdateRequest req) {
        BomItem item = bomRepo.findById(itemId).orElseThrow();
        String editor = req.editedBy() != null ? req.editedBy() : "engineer";

        if (req.partName() != null && !req.partName().equals(item.getPartName())) {
            logAudit(item.getDrawingId(), item.getId(), "partName", item.getPartName(), req.partName(), editor);
            item.setPartName(req.partName());
        }
        if (req.quantity() != null && !req.quantity().equals(item.getQuantity())) {
            logAudit(item.getDrawingId(), item.getId(), "quantity", String.valueOf(item.getQuantity()), String.valueOf(req.quantity()), editor);
            item.setQuantity(req.quantity());
        }
        if (req.materialSpec() != null && !req.materialSpec().equals(item.getMaterialSpec())) {
            logAudit(item.getDrawingId(), item.getId(), "materialSpec", item.getMaterialSpec(), req.materialSpec(), editor);
            item.setMaterialSpec(req.materialSpec());
        }
        return bomRepo.save(item);
    }

    private void logAudit(Long drawingId, Long entityId, String field, String oldVal, String newVal, String editor) {
        AuditLog log = new AuditLog();
        log.setDrawingId(drawingId);
        log.setEntityId(entityId);
        log.setEntityType("BOM_ITEM");
        log.setFieldName(field);
        log.setOldValue(oldVal);
        log.setNewValue(newVal);
        log.setEditedBy(editor);
        auditRepo.save(log);
    }
}