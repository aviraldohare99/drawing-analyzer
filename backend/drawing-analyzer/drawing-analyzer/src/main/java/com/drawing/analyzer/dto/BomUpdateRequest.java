package com.drawing.analyzer.dto;

public record BomUpdateRequest(
        String partName,
        Integer quantity,
        String materialSpec,
        String editedBy
) {}