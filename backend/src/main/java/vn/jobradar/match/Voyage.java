package vn.jobradar.match;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

import static org.springframework.http.HttpStatus.*;

@Service
class Voyage {
    static final int BATCH = 64;
    static final int DIMENSIONS = 1024;
    static final int GEMINI_MAX_CHARS = 4000;
    private static final Logger log = LoggerFactory.getLogger(Voyage.class);
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper json;
    private final String key;
    private final String model;
    private final URI endpoint;
    private final String geminiKey;
    private final String geminiModel;
    private final URI geminiBase;

    @Autowired
    Voyage(ObjectMapper json, @Value("${jobradar.voyage.api-key}") String key,
           @Value("${jobradar.voyage.model}") String model, @Value("${jobradar.voyage.base-url}") String base,
           @Value("${jobradar.gemini.api-key:}") String geminiKey,
           @Value("${jobradar.gemini.embed-model:gemini-embedding-001}") String geminiModel,
           @Value("${jobradar.gemini.base-url:https://generativelanguage.googleapis.com}") String geminiBase) {
        this.json = json;
        this.key = key == null ? "" : key.strip();
        this.model = model;
        this.endpoint = URI.create(base).resolve("/v1/embeddings");
        this.geminiKey = geminiKey == null ? "" : geminiKey.strip();
        String trimmedModel = geminiModel.strip();
        this.geminiModel = trimmedModel.startsWith("models/") ? trimmedModel.substring("models/".length()) : trimmedModel;
        this.geminiBase = URI.create(geminiBase.endsWith("/") ? geminiBase : geminiBase + "/");
    }

    Voyage(ObjectMapper json, String key, String model, String base) {
        this(json, key, model, base, "", "gemini-embedding-001", "https://generativelanguage.googleapis.com");
    }

    boolean enabled() { return !key.isBlank() || !geminiKey.isBlank(); }

    void requireEnabled() {
        if (!enabled()) throw new ResponseStatusException(SERVICE_UNAVAILABLE, "AI embedding is not configured");
    }

    static String trim(String text, int max) {
        text = text.strip();
        return text.length() <= max ? text : text.substring(0, max);
    }

    List<String> embed(List<String> input, String type) {
        requireEnabled();
        if (input.isEmpty() || input.size() > BATCH) throw new IllegalArgumentException("Invalid batch size");
        try {
            if (!key.isBlank()) return embedVoyage(input, type);
            return embedGemini(input, type);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(BAD_GATEWAY, "Embedding request interrupted", e);
        } catch (IOException e) {
            log.warn("Embedding failed: {}", e.getMessage());
            throw new ResponseStatusException(BAD_GATEWAY, "Could not generate embedding", e);
        }
    }

    private List<String> embedVoyage(List<String> input, String type) throws IOException, InterruptedException {
        var body = json.writeValueAsString(Map.of("input", input, "input_type", type, "model", model));
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + key).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("Voyage HTTP " + response.statusCode());
        var data = json.readTree(response.body()).path("data");
        if (!data.isArray() || data.size() != input.size()) throw new IOException("Invalid batch response");
        var vectors = new String[input.size()];
        for (int i = 0; i < data.size(); i++) {
            var item = data.get(i);
            int index = item.path("index").asInt(i);
            if (index < 0 || index >= vectors.length || vectors[index] != null)
                throw new IOException("Invalid embedding index");
            vectors[index] = validateVector(item.path("embedding"));
        }
        return List.of(vectors);
    }

    private List<String> embedGemini(List<String> input, String type) throws IOException, InterruptedException {
        String taskType = "query".equals(type) ? "RETRIEVAL_QUERY" : "RETRIEVAL_DOCUMENT";
        var requests = input.stream().map(text -> Map.of(
                "model", "models/" + geminiModel,
                "content", Map.of("parts", List.of(Map.of("text", trim(text, GEMINI_MAX_CHARS)))),
                "taskType", taskType,
                "outputDimensionality", DIMENSIONS
        )).toList();
        var body = json.writeValueAsString(Map.of("requests", requests));
        var url = geminiBase.resolve("v1beta/models/" + geminiModel + ":batchEmbedContents");
        var request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(60))
                .header("x-goog-api-key", geminiKey).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw geminiError(response.statusCode(), response.body());
        }
        var embeddings = json.readTree(response.body()).path("embeddings");
        if (!embeddings.isArray() || embeddings.size() != input.size())
            throw new IOException("Invalid Gemini batch response");
        var vectors = new String[input.size()];
        for (int i = 0; i < embeddings.size(); i++) {
            vectors[i] = validateVector(embeddings.get(i).path("values"));
        }
        return List.of(vectors);
    }

    private ResponseStatusException geminiError(int status, String body) {
        String raw = snippet(body);
        String detail = raw;
        try {
            String msg = json.readTree(body).path("error").path("message").asText("");
            if (!msg.isBlank()) detail = snippet(msg);
        } catch (Exception ignored) {}
        log.warn("Gemini embed failed with HTTP {}: {}", status, raw);
        String shortMsg = detail.length() <= 160 ? detail : detail.substring(0, 160) + "...";
        if (status == 429) {
            return new ResponseStatusException(TOO_MANY_REQUESTS, "Gemini rate limit reached");
        }
        return new ResponseStatusException(BAD_GATEWAY,
                shortMsg.isBlank() ? "Gemini embed HTTP " + status : "Gemini embed HTTP " + status + ": " + shortMsg);
    }

    private static String snippet(String body) {
        if (body == null) return "";
        String clean = body.replaceAll("\\s+", " ").strip();
        return clean.length() <= 300 ? clean : clean.substring(0, 300) + "...";
    }

    private static String validateVector(JsonNode vector) throws IOException {
        if (!vector.isArray() || vector.size() != DIMENSIONS) throw new IOException("Invalid embedding");
        boolean nonzero = false;
        for (var number : vector) {
            float value = number.floatValue();
            if (!number.isNumber() || !Float.isFinite(value)) throw new IOException("Invalid coordinate");
            nonzero |= value != 0;
        }
        if (!nonzero) throw new IOException("Empty embedding");
        return vector.toString();
    }
}
