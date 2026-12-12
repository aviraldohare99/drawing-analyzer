package com.drawing.analyzer;

import com.drawing.analyzer.service.GeminiVisionService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ExtractionAccuracyTest {

    @Autowired
    private GeminiVisionService visionService;

    @Test
    void verifyRevAExtractionAccuracy() throws Exception {
        String apiKey = System.getenv("GEMINI_API_KEY");
        Assumptions.assumeTrue(apiKey != null && !apiKey.isBlank(),
                "Skipping live accuracy test: GEMINI_API_KEY is not set.");

        Path samplePath = Path.of("samples", "rev_a.png");
        Assumptions.assumeTrue(Files.exists(samplePath),
                "Skipping test: samples/rev_a.png not found. Run SampleBlueprintGenerator first.");

        JsonNode result = visionService.extractDrawingMetadata(samplePath, "image/png");

        int totalChecks = 0;
        int passedChecks = 0;

        // 1. Title Block Ground Truth Checks (5 checks)
        JsonNode tb = result.path("titleBlock");
        totalChecks += 5;
        if (containsIgnoreCase(tb.path("partNumber").asString(""), "BRK-402-ASM")) passedChecks++;
        if (containsIgnoreCase(tb.path("revisionCode").asString(""), "A")) passedChecks++;
        if (containsIgnoreCase(tb.path("material").asString(""), "AL-6061-T6")) passedChecks++;
        if (containsIgnoreCase(tb.path("scale").asString(""), "1:2")) passedChecks++;
        if (containsIgnoreCase(tb.path("units").asString(""), "mm")) passedChecks++;

        // 2. BOM Ground Truth Checks (3 items + valid bboxes = 4 checks)
        Map<String, JsonNode> bomByItem = new HashMap<>();
        boolean allBomBboxesValid = true;
        for (JsonNode item : result.path("bomItems")) {
            bomByItem.put(item.path("itemNumber").asString("").trim(), item);
            if (!isValidBbox(item.path("bbox"))) {
                allBomBboxesValid = false;
            }
        }

        totalChecks += 4;
        if (matchesBom(bomByItem.get("1"), "Mounting Plate", 1, "AL-6061-T6")) passedChecks++;
        if (matchesBom(bomByItem.get("2"), "M6 Hex Bolt", 4, "Steel 8.8")) passedChecks++;
        if (matchesBom(bomByItem.get("3"), "Rubber Gasket", 2, "EPDM")) passedChecks++;
        if (!bomByItem.isEmpty() && allBomBboxesValid) passedChecks++;

        // 3. Callouts & Spatial Grounding Checks (3 checks)
        JsonNode callouts = result.path("callouts");
        boolean foundWidthDim = false;
        boolean foundHoleCallout = false;
        boolean allCalloutBboxesValid = true;

        for (JsonNode c : callouts) {
            String text = c.path("textValue").asString("");
            if (text.contains("180.0")) foundWidthDim = true;
            if (text.contains("10.0") || containsIgnoreCase(text, "4X")) foundHoleCallout = true;
            if (!isValidBbox(c.path("bbox"))) {
                allCalloutBboxesValid = false;
            }
        }

        totalChecks += 3;
        if (foundWidthDim) passedChecks++;
        if (foundHoleCallout) passedChecks++;
        if (callouts.isArray() && callouts.size() >= 3 && allCalloutBboxesValid) passedChecks++;

        double accuracy = (passedChecks * 100.0) / totalChecks;
        System.out.printf("Rev A Extraction Accuracy: %d/%d (%.1f%%)%n", passedChecks, totalChecks, accuracy);

        assertTrue(accuracy >= 85.0,
                String.format("Expected >= 85.0%% extraction accuracy, but got %.1f%% (%d/%d)",
                        accuracy, passedChecks, totalChecks));
    }

    private boolean matchesBom(JsonNode item, String expectedName, int expectedQty, String expectedMaterial) {
        if (item == null) return false;
        return containsIgnoreCase(item.path("partName").asString(""), expectedName)
                && item.path("quantity").asInt(-1) == expectedQty
                && containsIgnoreCase(item.path("materialSpec").asString(""), expectedMaterial);
    }

    private boolean isValidBbox(JsonNode bbox) {
        if (!bbox.isArray() || bbox.size() != 4) return false;
        int x = bbox.get(0).asInt(-1);
        int y = bbox.get(1).asInt(-1);
        int w = bbox.get(2).asInt(-1);
        int h = bbox.get(3).asInt(-1);
        return x >= 0 && y >= 0 && w > 0 && h > 0 && (x + w) <= 1050 && (y + h) <= 1050;
    }

    private boolean containsIgnoreCase(String actual, String expected) {
        return actual != null && actual.toLowerCase().contains(expected.toLowerCase());
    }
}