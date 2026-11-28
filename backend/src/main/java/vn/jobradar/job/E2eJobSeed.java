package vn.jobradar.job;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("e2e")
class E2eJobSeed implements CommandLineRunner {
    private final JdbcTemplate jdbc;

    E2eJobSeed(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        jdbc.update("""
                INSERT INTO job (source, url, title, level, district, lat, lng)
                SELECT 'e2e', 'https://example.test/jobs/' || slug, title, level, district, lat, lng
                FROM (VALUES
                    ('intern', 'Java Intern', 'INTERN', 'Quận 1', 10.7769, 106.7009),
                    ('fresher', 'Frontend Fresher', 'FRESHER', NULL, NULL, NULL),
                    ('junior', 'Junior QA Engineer', 'JUNIOR', NULL, NULL, NULL)
                ) AS seed(slug, title, level, district, lat, lng)
                WHERE NOT EXISTS (SELECT 1 FROM job)
                ON CONFLICT (url) DO NOTHING
                """);
    }
}
