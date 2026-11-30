package com.ejr.managekitchen.customer.assistant;

import com.ejr.managekitchen.customer.assistant.dto.ChatHistoryItem;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Client HTTP léger vers l'API Google Gemini (REST v1beta).
 * Lève {@link GeminiUnavailableException} si la clé est absente ou si l'appel échoue,
 * permettant à {@link AssistantService} de basculer en mode dégradé.
 */
@Component
public class GeminiClient {

    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public GeminiClient(
            @Value("${app.assistant.gemini.api-key:}") String apiKey,
            @Value("${app.assistant.gemini.model:gemini-2.5-flash}") String model,
            @Value("${app.assistant.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            @Value("${app.assistant.gemini.timeout-seconds:12}") int timeoutSeconds) {
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = model;

        int readMs = Math.max(2, timeoutSeconds) * 1000;
        int connectMs = Math.min(5000, readMs);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectMs);
        factory.setReadTimeout(readMs);

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    public String generateReply(String systemPrompt, List<ChatHistoryItem> history, String userMessage) {
        if (!isConfigured()) {
            throw new GeminiUnavailableException("Clé API Gemini non configurée");
        }

        List<Map<String, Object>> contents = new ArrayList<>();
        for (ChatHistoryItem item : history) {
            if (item == null || item.content() == null || item.content().isBlank()) {
                continue;
            }
            String geminiRole = "assistant".equalsIgnoreCase(item.role()) || "model".equalsIgnoreCase(item.role())
                    ? "model"
                    : "user";
            contents.add(Map.of(
                    "role", geminiRole,
                    "parts", List.of(Map.of("text", item.content().trim()))
            ));
        }
        contents.add(Map.of(
                "role", "user",
                "parts", List.of(Map.of("text", userMessage.trim()))
        ));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("system_instruction", Map.of(
                "parts", List.of(Map.of("text", systemPrompt))
        ));
        body.put("contents", contents);
        body.put("generationConfig", Map.of(
                "temperature", 0.4,
                "maxOutputTokens", 450
        ));

        try {
            JsonNode response = restClient.post()
                    .uri("/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            String text = extractText(response);
            if (text.isBlank()) {
                throw new GeminiUnavailableException("Réponse vide reçue de Gemini");
            }
            return text;
        } catch (GeminiUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new GeminiUnavailableException("Impossible de contacter Gemini : " + e.getMessage(), e);
        }
    }

    private static String extractText(JsonNode root) {
        if (root == null) {
            return "";
        }
        JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
        if (!parts.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            String chunk = part.path("text").asText("");
            if (!chunk.isEmpty()) {
                if (!sb.isEmpty()) {
                    sb.append("\n");
                }
                sb.append(chunk);
            }
        }
        return sb.toString().trim();
    }
}