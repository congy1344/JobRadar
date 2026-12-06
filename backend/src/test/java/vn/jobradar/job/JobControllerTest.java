package vn.jobradar.job;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.jobradar.crawler.Geocoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"jobradar.jwt.secret=test-only-secret-at-least-32-bytes", "jobradar.crawl.cron=-",
        "jobradar.crawl.run-on-startup=false", "jobradar.voyage.api-key=", "jobradar.anthropic.api-key="})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class JobControllerTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

    @Autowired MockMvc mvc;
    @Autowired JobRepository jobs;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;

    @Test
    void accountsAndSavedJobs() throws Exception {
        String me = "/api/me";
        String saved = me + "/saved-jobs";
        mvc.perform(get(me)).andExpect(status().isUnauthorized());
        mvc.perform(get(saved)).andExpect(status().isUnauthorized());
        mvc.perform(get(me).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        mvc.perform(credentials("register", "not-an-email", "password123")).andExpect(status().isBadRequest());
        mvc.perform(credentials("register", "reader@example.com", "short")).andExpect(status().isBadRequest());
        var registered = token("register", "reader@example.com");
        mvc.perform(get(me).header("Authorization", registered)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber()).andExpect(jsonPath("$.email").value("reader@example.com"));
        mvc.perform(credentials("register", "reader@example.com", "password123")).andExpect(status().isConflict());
        mvc.perform(credentials("login", "reader@example.com", "incorrect")).andExpect(status().isUnauthorized());
        String bearer = token("login", "reader@example.com");
        String other = token("register", "other@example.com");
        long a = jobs.save(job("first", "First", Job.Level.INTERN, null)).getId();
        long b = jobs.save(job("second", "Second", Job.Level.INTERN, null)).getId();
        for (long id : List.of(a, b, a)) {
            mvc.perform(put(saved + "/" + id).header("Authorization", bearer)).andExpect(status().isNoContent());
        }
        mvc.perform(put(saved + "/-1").header("Authorization", bearer)).andExpect(status().isNotFound());
        mvc.perform(get(saved).header("Authorization", other)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete(saved + "/" + b).header("Authorization", other)).andExpect(status().isNoContent());
        mvc.perform(get(saved).header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].title").value("Second"));
        for (int i = 0; i < 2; i++) {
            mvc.perform(delete(saved + "/" + b).header("Authorization", bearer)).andExpect(status().isNoContent());
        }
        mvc.perform(get(saved).header("Authorization", bearer)).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("First"));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder credentials(
            String action, String email, String password) throws Exception {
        return post("/api/auth/" + action).contentType("application/json")
                .content(json.writeValueAsBytes(java.util.Map.of("email", email, "password", password)));
    }

    private String token(String action, String email) throws Exception {
        var response = mvc.perform(credentials(action, email, "password123")).andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString()).andReturn().getResponse();
        return "Bearer " + json.readTree(response.getContentAsByteArray()).get("token").asText();
    }

    @Test
    void distanceFiltersBeforePaging() throws Exception {
        jobs.deleteAll();
        var near = job("near", "Near", Job.Level.INTERN, null);
        near.setLat(10.78);
        near.setLng(106.69);
        var far = job("far", "Far", Job.Level.INTERN, null);
        far.setLat(10.78);
        far.setLng(107.0);
        jobs.saveAll(List.of(near, far, job("unknown", "Unknown", Job.Level.INTERN, null)));
        mvc.perform(get("/api/jobs").param("lat", "10.77")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/jobs").param("lat", "10.77").param("lng", "106.7").param("radiusKm", "3")
                        .param("level", "INTERN").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Near"));
    }

    @Test
    void cachesBothAddressMissAndDistrictHit() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var queries = new ArrayList<String>();
        server.createContext("/search", exchange -> {
            queries.add(exchange.getRequestURI().getRawQuery());
            String body = queries.size() == 1 ? "[]" : "[{\"lat\":\"10.7\",\"lon\":\"106.6\"}]";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (var out = exchange.getResponseBody()) { out.write(bytes); }
        });
        server.start();
        var geocoder = new Geocoder(db, json, "http://127.0.0.1:" + server.getAddress().getPort());
        var job = new Job();
        job.setAddress("Example street");
        job.setDistrict("District 1");
        job.setRegion("HCMC");
        try {
            geocoder.geocode(job);
        } finally {
            server.stop(0);
        }
        assertThat(queries).containsExactly("format=json&limit=1&countrycodes=vn&q=Example+street",
                "format=json&limit=1&countrycodes=vn&q=District+1%2C+HCMC");
        job.setLat(null);
        job.setLng(null);
        geocoder.geocode(job); // both lookups must succeed with the HTTP server offline
        assertThat(job.getLat()).isEqualTo(10.7);
        assertThat(job.getLng()).isEqualTo(106.6);
    }

    @Test
    void filtersByLevelAndSalary() throws Exception {
        jobs.deleteAll();
        jobs.save(job("a", "Java Intern", Job.Level.INTERN, 5_000_000L));
        jobs.save(job("b", "React Fresher", Job.Level.FRESHER, 12_000_000L));
        jobs.save(job("c", "Go Intern", Job.Level.INTERN, null));

        mvc.perform(get("/api/jobs").param("level", "INTERN").param("minSalary", "8000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Go Intern"))
                .andExpect(jsonPath("$.content[0].skills[0]").value("java"));
    }

    @Test
    void normalizesDistrictEscapesLikeAndValidatesPagination() throws Exception {
        jobs.deleteAll();
        var q1 = job("q1", "Java 100% Remote", Job.Level.INTERN, null);
        q1.setDistrict("Quận 1");
        var cg = job("cg", "Backend Intern", Job.Level.INTERN, null);
        cg.setDistrict("Cầu Giấy");
        jobs.saveAll(List.of(q1, cg));

        mvc.perform(get("/api/jobs").param("district", "q1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Java 100% Remote"));
        mvc.perform(get("/api/jobs").param("district", "cầu giấy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Backend Intern"));
        mvc.perform(get("/api/jobs").param("q", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Java 100% Remote"));
        mvc.perform(get("/api/jobs").param("size", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(50));
        mvc.perform(get("/api/jobs").param("sort", "nonexistent"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/jobs/filters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.districts[0]").value("Cầu Giấy"))
                .andExpect(jsonPath("$.districts[1]").value("Quận 1"));
    }

    private static Job job(String url, String title, Job.Level level, Long salaryMax) {
        var j = new Job();
        j.setSource("test");
        j.setUrl(url);
        j.setTitle(title);
        j.setLevel(level);
        j.setSalaryMax(salaryMax);
        j.setSkills(List.of("java"));
        return j;
    }
}
