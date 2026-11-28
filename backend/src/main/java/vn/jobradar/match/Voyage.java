package vn.jobradar.match;

import com.fasterxml.jackson.databind.ObjectMapper;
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
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper json;
    private final String key;
    private final String model;
    private final URI endpoint;

    Voyage(ObjectMapper json, @Value("${jobradar.voyage.api-key}") String key,
           @Value("${jobradar.voyage.model}") String model, @Value("${jobradar.voyage.base-url}") String base) {
        this.json = json;
        this.key = key;
        this.model = model;
        this.endpoint = URI.create(base).resolve("/v1/embeddings");
    }

    boolean enabled() { return !key.isBlank(); }

    void requireEnabled() {
        if (!enabled()) throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Voyage AI is not configured");
    }

    static String trim(String text, int max) {
        text = text.strip();
        return text.length() <= max ? text : text.substring(0, max);
    }

    List<String> embed(List<String> input, String type) {
        requireEnabled();
        if (input.isEmpty() || input.size() > BATCH) throw new IllegalArgumentException("Invalid batch size");
        try {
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
                var vector = item.path("embedding");
                if (index < 0 || index >= vectors.length || vectors[index] != null || !vector.isArray()
                        || vector.size() != 1024) throw new IOException("Invalid embedding");
                boolean nonzero = false;
                for (var number : vector) {
                    float value = number.floatValue();
                    if (!number.isNumber() || !Float.isFinite(value)) throw new IOException("Invalid coordinate");
                    nonzero |= value != 0;
                }
                if (!nonzero) throw new IOException("Empty embedding");
                vectors[index] = vector.toString();
            }
            return List.of(vectors);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(BAD_GATEWAY, "Embedding request interrupted", e);
        } catch (IOException e) {
            throw new ResponseStatusException(BAD_GATEWAY, "Could not generate embedding", e);
        }
    }
}
