package com.drawing.analyzer.dto;

import java.util.List;

public record DiffResponse(
        List<BomChange> bomChanges,
        List<VisualChange> visualChanges
) {
    public record BomChange(String itemNumber, String changeType, String field, String oldValue, String newValue) {}
    public record VisualChange(String changeType, String description, int[] bbox) {}
}