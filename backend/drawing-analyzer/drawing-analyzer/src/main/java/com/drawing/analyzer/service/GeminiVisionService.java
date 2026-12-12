package com.drawing.analyzer.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;


import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class GeminiVisionService {

    private final RestClient restClient;
    private final JsonMapper jsonMapper;

    @Value("${app.gemini.api-key}")
    private String apiKey;

    @Value("${app.gemini.model}")
    private String model;

    public GeminiVisionService(JsonMapper jsonMapper) {
        this.restClient = RestClient.create();
        this.jsonMapper = jsonMapper;
    }

    public JsonNode extractDrawingMetadata(Path imagePath, String mimeType) throws Exception {
        String prompt = """
            Analyze this 2D engineering drawing and return ONLY valid JSON matching this exact structure:
            {
              "titleBlock": {
                "partNumber": "string", "revisionCode": "string", "material": "string",
                "scale": "string", "units": "string", "authorDate": "string"
              },
              "bomItems": [
                {
                  "itemNumber": "1", "parentItemNumber": null, "partName": "string",
                  "quantity": 1, "materialSpec": "string", "bbox": [x, y, width, height]
                }
              ],
              "callouts": [
                { "calloutType": "DIMENSION|TOLERANCE|NOTE", "textValue": "string", "bbox": [x, y, width, height] }
              ]
            }
            Use normalized 0-1000 coordinates for bbox [x, y, width, height] where (0,0) is top-left.
            """;

        List<Object> parts = List.of(
                Map.of("text", prompt),
                inlineImagePart(imagePath, mimeType)
        );
        return callGeminiWithRetry(parts);
    }

    public JsonNode compareDrawingsVisually(Path revAPath, String mimeA, Path revBPath, String mimeB) throws Exception {
        String prompt = """
            Compare Image 1 (Revision A) and Image 2 (Revision B) of this engineering drawing.
            Identify visual or geometric changes (added, removed, or moved features/annotations).
            Return ONLY valid JSON:
            {
              "visualChanges": [
                { "changeType": "ADDED|REMOVED|MOVED", "description": "short description", "bbox": [x, y, width, height] }
              ]
            }
            Use normalized 0-1000 coordinates on Revision B for bbox [x, y, width, height].
            """;

        List<Object> parts = List.of(
                Map.of("text", prompt),
                inlineImagePart(revAPath, mimeA),
                inlineImagePart(revBPath, mimeB)
        );
        return callGeminiWithRetry(parts);
    }

    private Map<String, Object> inlineImagePart(Path path, String mimeType) throws Exception {
        String base64 = Base64.getEncoder().encodeToString(Files.readAllBytes(path));
        return Map.of("inline_data", Map.of(
                "mime_type", mimeType != null ? mimeType : "image/png",
                "data", base64
        ));
    }

    private JsonNode callGeminiWithRetry(List<Object> parts) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;

        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", parts)),
                "generationConfig", Map.of("responseMimeType", "application/json", "temperature", 0.1)
        );

        int maxRetries = 3;
        long backoffMs = 2000;

        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                String rawResponse = restClient.post()
                        .uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(String.class);

                JsonNode root = jsonMapper.readTree(rawResponse);
                String text = root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asString();
                return jsonMapper.readTree(text);
            } catch (HttpStatusCodeException ex) {
                int code = ex.getStatusCode().value();
                if ((code == 429 || code == 503) && attempt < maxRetries) {
                    Thread.sleep(backoffMs);
                    backoffMs *= 2;
                } else {
                    throw ex;
                }
            }
        }
        throw new RuntimeException("Gemini API failed after retries");
    }
}