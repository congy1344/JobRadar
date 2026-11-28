package vn.jobradar.job;

import org.junit.jupiter.api.Test;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class JobControllerTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

    @Autowired MockMvc mvc;
    @Autowired JobRepository jobs;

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
