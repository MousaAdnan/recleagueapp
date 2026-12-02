package com.mousa.recleagueapp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Thin wrapper over the Cloud Vision REST endpoint.
 *
 * Uses plain HTTP and an API key rather than the google-cloud-vision client library: the
 * library pulls in a large gRPC dependency tree and wants service-account credentials on
 * disk, which is a lot of machinery for one annotate call.
 */
@Component
public class GoogleVisionClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleVisionClient.class);

    private static final String ENDPOINT = "https://vision.googleapis.com/v1/images:annotate";

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String apiKey;

    public GoogleVisionClient(@Value("${google.vision.api-key:}") String apiKey) {
        this.apiKey = apiKey;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** One word on the page, with the bounding box Vision gave it. */
    public record Word(String text, double left, double top, double right, double bottom) {
        public double centerX() { return (left + right) / 2; }
        public double centerY() { return (top + bottom) / 2; }
        public double height()  { return bottom - top; }
    }

    /**
     * Runs document text detection and returns every word with its box. The first
     * textAnnotation is the whole page, so it is skipped.
     */
    public List<Word> detectWords(byte[] image) {
        if (!isConfigured()) {
            throw new ScorecardUnavailableException(
                    "GOOGLE_VISION_API_KEY is not set — scorecard scanning is unavailable.");
        }

        JsonNode response = post(buildRequest(image));

        JsonNode first = response.path("responses").path(0);
        if (first.has("error")) {
            String message = first.path("error").path("message").asText("unknown error");
            throw new ScorecardUnreadableException("Cloud Vision could not read that image: " + message);
        }

        List<Word> words = new ArrayList<>();
        JsonNode annotations = first.path("textAnnotations");
        for (int i = 1; i < annotations.size(); i++) {
            JsonNode annotation = annotations.get(i);
            String text = annotation.path("description").asText("").trim();
            if (text.isEmpty()) {
                continue;
            }
            JsonNode vertices = annotation.path("boundingPoly").path("vertices");
            if (!vertices.isArray() || vertices.isEmpty()) {
                continue;
            }

            double left = Double.MAX_VALUE, top = Double.MAX_VALUE;
            double right = -Double.MAX_VALUE, bottom = -Double.MAX_VALUE;
            for (JsonNode vertex : vertices) {
                // Vision omits x or y entirely when the value is 0.
                double x = vertex.path("x").asDouble(0);
                double y = vertex.path("y").asDouble(0);
                left = Math.min(left, x);
                right = Math.max(right, x);
                top = Math.min(top, y);
                bottom = Math.max(bottom, y);
            }
            words.add(new Word(text, left, top, right, bottom));
        }

        log.debug("Cloud Vision returned {} words", words.size());
        return words;
    }

    private String buildRequest(byte[] image) {
        ObjectNode root = mapper.createObjectNode();
        ArrayNode requests = root.putArray("requests");
        ObjectNode request = requests.addObject();

        request.putObject("image")
                .put("content", Base64.getEncoder().encodeToString(image));

        ObjectNode feature = request.putArray("features").addObject();
        // DOCUMENT_TEXT_DETECTION is the dense-text model — it holds table rows together
        // far better than plain TEXT_DETECTION.
        feature.put("type", "DOCUMENT_TEXT_DETECTION");

        request.putObject("imageContext")
                .putArray("languageHints").add("en");

        return root.toString();
    }

    private JsonNode post(String body) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ENDPOINT + "?key=" + apiKey))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ScorecardUnavailableException("Could not reach Cloud Vision: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScorecardUnavailableException("Interrupted while calling Cloud Vision", e);
        }

        if (response.statusCode() != 200) {
            // The key itself is never in the body, but the URL is — keep it out of logs.
            throw new ScorecardUnavailableException(
                    "Cloud Vision returned HTTP " + response.statusCode() + ": " + summarise(response.body()));
        }

        try {
            return mapper.readTree(response.body());
        } catch (IOException e) {
            throw new ScorecardUnavailableException("Cloud Vision returned a response we could not parse", e);
        }
    }

    private String summarise(String body) {
        if (body == null || body.isBlank()) {
            return "(empty response)";
        }
        try {
            JsonNode error = mapper.readTree(body).path("error");
            if (!error.isMissingNode()) {
                return error.path("message").asText(body);
            }
        } catch (IOException ignored) {
            // Fall through to the raw body.
        }
        return body.length() > 300 ? body.substring(0, 300) + "…" : body;
    }
}
