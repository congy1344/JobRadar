package vn.jobradar.match;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiAiTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void embedsBatchWithGemini1024Dimensions() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var capturedBody = new AtomicReference<String>();
        var capturedKey = new AtomicReference<String>();
        var capturedPath = new AtomicReference<String>();

        server.createContext("/v1beta/models/gemini-embedding-001:batchEmbedContents", exchange -> {
            try (exchange) {
                capturedPath.set(exchange.getRequestURI().getPath());
                capturedKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
                String reqJson = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                capturedBody.set(reqJson);
                int count = json.readTree(reqJson).path("requests").size();
                var embeddings = new java.util.ArrayList<Map<String, Object>>();
                for (int i = 0; i < count; i++) {
                    var v = new float[1024];
                    v[i] = 0.75f;
                    embeddings.add(Map.of("values", v));
                }
                var bytes = json.writeValueAsBytes(Map.of("embeddings", embeddings));
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var base = "http://127.0.0.1:" + server.getAddress().getPort();
            var voyage = new Voyage(json, "", "voyage-3.5", "https://api.voyageai.com",
                    "gem-key", "gemini-embedding-001", base);
            assertThat(voyage.enabled()).isTrue();

            var vectors = voyage.embed(List.of("Java Spring", "React TypeScript"), "document");
            assertThat(vectors).hasSize(2);
            assertThat(capturedKey.get()).isEqualTo("gem-key");
            assertThat(capturedPath.get()).isEqualTo("/v1beta/models/gemini-embedding-001:batchEmbedContents");

            var req = json.readTree(capturedBody.get()).path("requests");
            assertThat(req).hasSize(2);
            assertThat(req.get(0).path("taskType").asText()).isEqualTo("RETRIEVAL_DOCUMENT");
            assertThat(req.get(0).path("outputDimensionality").asInt()).isEqualTo(1024);

            voyage.embed(List.of("x".repeat(6000)), "query");
            var req2 = json.readTree(capturedBody.get()).path("requests").get(0);
            assertThat(req2.path("taskType").asText()).isEqualTo("RETRIEVAL_QUERY");
            assertThat(req2.path("content").path("parts").get(0).path("text").asText())
                    .hasSize(Voyage.GEMINI_MAX_CHARS);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void explainsWithGeminiAndRejectsSafetyRefusal() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var mode = new AtomicReference<>("ok");
        var capturedKey = new AtomicReference<String>();
        var capturedReq = new AtomicReference<String>();

        server.createContext("/v1beta/models/gemini-flash-latest:generateContent", exchange -> {
            try (exchange) {
                capturedKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
                capturedReq.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                if ("429".equals(mode.get())) {
                    var err = "{\"error\":{\"code\":429}}".getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(429, err.length);
                    exchange.getResponseBody().write(err);
                    return;
                }
                if ("400".equals(mode.get())) {
                    var err = "{\"error\":{\"code\":400,\"message\":\"API key not valid\"}}".getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(400, err.length);
                    exchange.getResponseBody().write(err);
                    return;
                }
                Map<String, Object> body;
                if ("safety".equals(mode.get())) {
                    body = Map.of("candidates", List.of(Map.of("finishReason", "SAFETY")));
                } else {
                    String payload = json.writeValueAsString(new CvCoach.Explanation(
                            88, List.of("Java"), List.of("Docker"), List.of("Thêm dự án Spring"), "Khá phù hợp"));
                    body = Map.of("candidates", List.of(Map.of(
                            "finishReason", "STOP",
                            "content", Map.of("parts", List.of(
                                    Map.of("thought", true, "text", "internal reasoning"),
                                    Map.of("text", "```json\n" + payload + "\n```")
                            ))
                    )));
                }
                var bytes = json.writeValueAsBytes(body);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var base = "http://127.0.0.1:" + server.getAddress().getPort();
            var coach = new CvCoach(json, "", "claude-opus-5-5", "gem-key", "gemini-flash-latest", base);
            var explanation = coach.explain("Java Spring CV", "Backend Fresher JD");
            assertThat(capturedKey.get()).isEqualTo("gem-key");
            assertThat(json.readTree(capturedReq.get()).path("generationConfig").has("thinkingConfig")).isFalse();
            assertThat(explanation.score()).isEqualTo(88);
            assertThat(explanation.matchedSkills()).containsExactly("Java");
            assertThat(explanation.summary()).isEqualTo("Khá phù hợp");

            mode.set("safety");
            assertThatThrownBy(() -> coach.explain("CV", "JD"))
                    .isInstanceOf(ResponseStatusException.class)
                    .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                            .isEqualTo(HttpStatus.BAD_GATEWAY));

            mode.set("400");
            assertThatThrownBy(() -> coach.explain("CV", "JD"))
                    .isInstanceOf(ResponseStatusException.class)
                    .satisfies(ex -> {
                        var rse = (ResponseStatusException) ex;
                        assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
                        assertThat(rse.getReason()).contains("API key not valid");
                    });

            mode.set("429");
            assertThatThrownBy(() -> coach.explain("CV", "JD"))
                    .isInstanceOf(ResponseStatusException.class)
                    .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                            .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void fallsBackToNextGeminiModelOn503HighDemand() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-flash-latest:generateContent", exchange -> {
            try (exchange) {
                var err = "{\"error\":{\"code\":503,\"message\":\"high demand\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(503, err.length);
                exchange.getResponseBody().write(err);
            }
        });
        server.createContext("/v1beta/models/gemini-3.5-flash-lite:generateContent", exchange -> {
            try (exchange) {
                String payload = json.writeValueAsString(new CvCoach.Explanation(
                        91, List.of("Spring"), List.of(), List.of("Giữ nguyên"), "Rất phù hợp"));
                var body = Map.of("candidates", List.of(Map.of(
                        "finishReason", "STOP",
                        "content", Map.of("parts", List.of(Map.of("text", payload)))
                )));
                var bytes = json.writeValueAsBytes(body);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var base = "http://127.0.0.1:" + server.getAddress().getPort();
            var coach = new CvCoach(json, "", "claude-opus-5-5", "gem-key",
                    "gemini-flash-latest,gemini-3.5-flash-lite", base);
            var explanation = coach.explain("Spring CV", "Java JD");
            assertThat(explanation.score()).isEqualTo(91);
            assertThat(explanation.summary()).isEqualTo("Rất phù hợp");
        } finally {
            server.stop(0);
        }
    }
}
