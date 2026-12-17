package com.parallax.vehiclepassport.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Asks Gemini to explain the verdict in plain language.
 * Retries, tries backup models, and falls back to a template so the demo never breaks.
 * (Port of explain() from the old server/index.js.)
 */
@Service
public class GeminiService {

    private static final List<String> MODELS =
            List.of("gemini-3.8-flash", "gemini-flash-latest", "gemini-2.5-flash", "gemini-3.1-flash-lite");

    public record Explanation(String text, String source, String debug) {}

    private final String apiKey;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper mapper = new ObjectMapper();

    public GeminiService(@Value("${gemini.api-key:}") String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public boolean hasKey() {
        return !apiKey.isEmpty();
    }

    public String firstModel() {
        return MODELS.get(0);
    }

    public Explanation explain(String status, List<String> findings) {
        String joined = String.join(" ", findings);
        String fallback = status + ". " + joined;
        if (apiKey.isEmpty()) {
            return new Explanation(fallback, "fallback", "no GEMINI_API_KEY");
        }

        String prompt = "You are writing a short note for a used-car buyer. "
                + "Write exactly 3 plain sentences in your own words. Do not copy the findings word for word, "
                + "and do not start with the verdict word.\n"
                + "Sentence 1: say that the odometer records for this vehicle do not add up, naming the main problem briefly.\n"
                + "Sentence 2: say what the buyer should do, which is to ask the seller to explain the gap.\n"
                + "Sentence 3: recommend an independent inspection before buying.\n"
                + "Do not say or imply fraud, tampering, or wrongdoing, and do not guess causes.\n"
                + "Verdict: " + status + ". Findings: " + joined;

        List<String> errors = new ArrayList<>();
        for (String model : MODELS) {
            for (int attempt = 1; attempt <= 2; attempt++) {
                try {
                    String body = mapper.writeValueAsString(
                            Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))));
                    HttpRequest request = HttpRequest.newBuilder(URI.create(
                                    "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
                            .timeout(Duration.ofSeconds(20))
                            .header("Content-Type", "application/json")
                            .header("x-goog-api-key", apiKey)
                            .POST(HttpRequest.BodyPublishers.ofString(body))
                            .build();
                    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                    String text = extractText(response.body());
                    if (!text.isEmpty()) {
                        return new Explanation(text, "gemini", model);
                    }
                    int code = response.statusCode();
                    errors.add(model + "#" + attempt + ": HTTP " + code);
                    if (code != 429 && code != 500 && code != 503) {
                        break; // not worth retrying this model
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    errors.add(model + "#" + attempt + ": interrupted");
                    return new Explanation(fallback, "fallback", String.join(" | ", errors));
                } catch (Exception e) {
                    errors.add(model + "#" + attempt + ": " + e.getMessage());
                }
                pause(600);
            }
        }
        String debug = String.join(" | ", errors);
        if (debug.length() > 300) {
            debug = debug.substring(0, 300);
        }
        return new Explanation(fallback, "fallback", debug);
    }

    /** Pulls candidates[0].content.parts[*].text out of Gemini's JSON reply. */
    private String extractText(String json) throws Exception {
        JsonNode parts = mapper.readTree(json).path("candidates").path(0).path("content").path("parts");
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            sb.append(part.path("text").asText(""));
        }
        return sb.toString().trim();
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
