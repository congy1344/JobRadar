package vn.jobradar.match;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"jobradar.jwt.secret=test-only-secret-at-least-32-bytes", "jobradar.crawl.cron=-",
        "jobradar.crawl.run-on-startup=false", "jobradar.voyage.backfill-cron=-", "jobradar.voyage.api-key=test",
        "jobradar.anthropic.api-key="})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class MatchControllerTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

    private static HttpServer server;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;
    @Autowired JobEmbeddings embeddings;
    @MockitoBean CvCoach coach;

    @DynamicPropertySource
    static void voyage(DynamicPropertyRegistry properties) throws IOException {
        var mapper = new ObjectMapper();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/embeddings", exchange -> {
            try (exchange) {
                var request = mapper.readTree(exchange.getRequestBody());
                var input = request.path("input");
                boolean query = request.path("input_type").asText().equals("query");
                if (!"Bearer test".equals(exchange.getRequestHeaders().getFirst("Authorization"))
                        || !"voyage-3.5".equals(request.path("model").asText())
                        || (!query && !"document".equals(request.path("input_type").asText()))
                        || (query && !input.get(0).asText().startsWith("My CV"))) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
                var data = new ArrayList<Map<String, Object>>();
                for (int i = input.size() - 1; i >= 0; i--) {
                    var vector = new float[1024];
                    vector[query || input.get(i).asText().contains("Java") ? 0 : 1] = 1;
                    data.add(Map.of("index", i, "embedding", vector));
                }
                var bytes = mapper.writeValueAsBytes(Map.of("data", data));
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        properties.add("jobradar.voyage.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        if (server != null) server.stop(0);
    }

    private String register(String email) throws Exception {
        var response = mvc.perform(post("/api/auth/register").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + json.readTree(response.getContentAsByteArray()).get("token").asText();
    }

    private MockMultipartFile pdf(String filename, String text) throws IOException {
        try (var doc = new PDDocument(); var out = new ByteArrayOutputStream()) {
            var page = new PDPage();
            doc.addPage(page);
            try (var stream = new PDPageContentStream(doc, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                stream.newLineAtOffset(20, 700);
                stream.showText(text);
                stream.endText();
            }
            doc.save(out);
            return new MockMultipartFile("file", filename, "application/pdf", out.toByteArray());
        }
    }

    @Test
    void rejectsInvalidUploads() throws Exception {
        String user = register("pdf@example.com");
        var invalid = new MockMultipartFile("file", "fake.pdf", "application/pdf", new byte[]{0, 1, 2});
        mvc.perform(multipart("/api/me/cv").file(invalid)).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/me/cv").file(invalid).header("Authorization", user))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart("/api/me/cv").file(pdf("short.pdf", "Too short")).header("Authorization", user))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("scanned PDFs are not supported"));
        mvc.perform(get("/api/me/cv").header("Authorization", user)).andExpect(status().isNotFound());
    }

    @Test
    void ranksJobsAndCachesExplanationUntilReplacement() throws Exception {
        String user = register("cv@example.com");
        String other = register("private@example.com");
        String cv = "/api/me/cv";
        String matches = "/api/me/matches";
        mvc.perform(get(matches).header("Authorization", user)).andExpect(status().isNotFound());
        db.sql("insert into job(source,url,title,level) values ('test','design','Design','INTERN')").update();
        long id = db.sql("insert into job(source,url,title,level) values ('test','java','Java','FRESHER') returning id")
                .query(Long.class).single();
        embeddings.backfill();
        String text = "My CV " + "Java Spring SQL projects. ".repeat(10);
        mvc.perform(multipart(cv).file(pdf("first.pdf", text)).header("Authorization", user))
                .andExpect(status().isOk()).andExpect(jsonPath("$.chars").value(text.strip().length()));
        mvc.perform(get(cv).header("Authorization", user)).andExpect(jsonPath("$.filename").value("first.pdf"))
                .andExpect(jsonPath("$.uploadedAt").isString());
        mvc.perform(get(matches).header("Authorization", user)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].job.id").value(id)).andExpect(jsonPath("$[0].score").value(100))
                .andExpect(jsonPath("$[0].job.embedding").doesNotExist()).andExpect(jsonPath("$[1].score").value(0));
        mvc.perform(get(matches).param("level", "INTERN").param("limit", "1").header("Authorization", user))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].job.title").value("Design"));
        String explain = matches + "/" + id + "/explain";
        mvc.perform(post(explain).header("Authorization", other)).andExpect(status().isNotFound());
        when(coach.explain(anyString(), anyString())).thenReturn(new CvCoach.Explanation(80,
                List.of("Java"), List.of("Docker"), List.of("Add examples"), "Good fit"));
        for (int i = 0; i < 2; i++)
            mvc.perform(post(explain).header("Authorization", user)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.summary").value("Good fit"));
        verify(coach, times(1)).explain(anyString(), anyString());
        mvc.perform(multipart(cv).file(pdf("new.pdf", text)).header("Authorization", user))
                .andExpect(jsonPath("$.filename").value("new.pdf"));
        mvc.perform(post(explain).header("Authorization", user)).andExpect(status().isOk());
        verify(coach, times(2)).explain(anyString(), anyString());
        mvc.perform(delete(cv).header("Authorization", user)).andExpect(status().isNoContent());
        mvc.perform(get(matches).header("Authorization", user)).andExpect(status().isNotFound());
        org.assertj.core.api.Assertions.assertThat(db.sql("select count(*) from match_explanation")
                .query(Integer.class).single()).isZero();
    }
}
