package com.drawing.analyzer.service;

import com.drawing.analyzer.dto.DiffResponse;
import com.drawing.analyzer.model.BomItem;
import com.drawing.analyzer.model.Drawing;
import com.drawing.analyzer.repository.BomItemRepository;
import com.drawing.analyzer.repository.DrawingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DiffService {

    private final DrawingRepository drawingRepo;
    private final BomItemRepository bomRepo;
    private final GeminiVisionService visionService;

    public DiffResponse compareRevisions(Long revAId, Long revBId) throws Exception {
        Drawing revA = drawingRepo.findById(revAId).orElseThrow();
        Drawing revB = drawingRepo.findById(revBId).orElseThrow();

        // 1. Deterministic BOM Diff
        Map<String, BomItem> mapA = bomRepo.findByDrawingIdOrderByItemNumberAsc(revAId)
                .stream().collect(Collectors.toMap(BomItem::getItemNumber, Function.identity(), (a, b) -> a));
        Map<String, BomItem> mapB = bomRepo.findByDrawingIdOrderByItemNumberAsc(revBId)
                .stream().collect(Collectors.toMap(BomItem::getItemNumber, Function.identity(), (a, b) -> a));

        List<DiffResponse.BomChange> bomChanges = new ArrayList<>();

        for (Map.Entry<String, BomItem> entry : mapB.entrySet()) {
            String key = entry.getKey();
            BomItem itemB = entry.getValue();
            if (!mapA.containsKey(key)) {
                bomChanges.add(new DiffResponse.BomChange(key, "ADDED", "row", null, itemB.getPartName()));
            } else {
                BomItem itemA = mapA.get(key);
                if (!Objects.equals(itemA.getQuantity(), itemB.getQuantity())) {
                    bomChanges.add(new DiffResponse.BomChange(key, "MODIFIED", "quantity",
                            String.valueOf(itemA.getQuantity()), String.valueOf(itemB.getQuantity())));
                }
                if (!Objects.equals(itemA.getMaterialSpec(), itemB.getMaterialSpec())) {
                    bomChanges.add(new DiffResponse.BomChange(key, "MODIFIED", "materialSpec",
                            itemA.getMaterialSpec(), itemB.getMaterialSpec()));
                }
            }
        }
        for (String key : mapA.keySet()) {
            if (!mapB.containsKey(key)) {
                bomChanges.add(new DiffResponse.BomChange(key, "REMOVED", "row", mapA.get(key).getPartName(), null));
            }
        }

        // 2. Visual Diff via Gemini Vision
        List<DiffResponse.VisualChange> visualChanges = new ArrayList<>();
        JsonNode visualNode = visionService.compareDrawingsVisually(
                Path.of(revA.getFilePath()), revA.getContentType(),
                Path.of(revB.getFilePath()), revB.getContentType()
        );
        for (JsonNode vc : visualNode.path("visualChanges")) {
            JsonNode b = vc.path("bbox");
            int[] bbox = (b.isArray() && b.size() == 4)
                    ? new int[]{b.get(0).asInt(), b.get(1).asInt(), b.get(2).asInt(), b.get(3).asInt()}
                    : new int[]{0, 0, 0, 0};
            visualChanges.add(new DiffResponse.VisualChange(
                    vc.path("changeType").asString("MODIFIED"),
                    vc.path("description").asString(""),
                    bbox
            ));
        }

        return new DiffResponse(bomChanges, visualChanges);
    }
}