package com.drawing.analyzer.dto;

import com.drawing.analyzer.model.*;
import java.util.List;

public record DrawingResponse(
        Drawing drawing,
        List<BomItem> bomItems,
        List<Callout> callouts,
        List<AuditLog> auditLogs
) {}