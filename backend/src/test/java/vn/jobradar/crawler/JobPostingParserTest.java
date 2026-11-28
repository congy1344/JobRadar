package vn.jobradar.crawler;

import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import vn.jobradar.job.Job;

import java.io.IOException;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class JobPostingParserTest {

    private static Job parse(String source, String fixture) throws IOException {
        try (var in = JobPostingParserTest.class.getResourceAsStream("/fixtures/" + fixture)) {
            var doc = Jsoup.parse(in, "UTF-8", "");
            return JobPostingParser.parse(source, "https://example/" + fixture, doc).orElseThrow();
        }
    }

    @Test
    void topdev() throws IOException {
        var job = parse("topdev", "topdev-detail.html");
        assertThat(job.getTitle()).isEqualTo("AI Engineer");
        assertThat(job.getCompany()).isEqualTo("Globaltech");
        assertThat(job.getSkills()).containsExactly("Python", "NLP", "AI");
        assertThat(job.getDistrict()).isEqualTo("Quận Phú Nhuận");
        assertThat(job.getAddress()).isEqualTo("., Phường 02, Quận Phú Nhuận, Thành phố Hồ Chí Minh, Hồ Chí Minh");
        assertThat(job.getSalaryMin()).isNull(); // "Negotiable"
        assertThat(job.getSalaryMax()).isNull();
        assertThat(job.getDescription()).isEqualTo("Build & ship APIs.");
        assertThat(job.getPostedAt()).isEqualTo(Instant.parse("2026-11-21T17:00:00Z"));
    }

    @Test
    void itviec() throws IOException {
        var job = parse("itviec", "itviec-detail.html");
        assertThat(job.getTitle()).isEqualTo("Back End Developer C#");
        assertThat(job.getCompany()).isEqualTo("Persol Career Tech Studio Vietnam");
        assertThat(job.getDistrict()).isEqualTo("Quận 3");
        assertThat(job.getAddress()).isEqualTo("4th Floor An Phu Plaza, Xuan Hoa Ward, Quận 3, Hồ Chí Minh");
        assertThat(job.getSalaryMin()).isEqualTo(750 * Normalizer.USD_TO_VND);
        assertThat(job.getSalaryMax()).isEqualTo(1750 * Normalizer.USD_TO_VND);
        assertThat(job.getLevel()).isEqualTo(Job.Level.JUNIOR); // 10 months experience
    }

    @Test
    void addressSkipsMissingAndRepeatedParts() {
        assertThat(JobPostingParser.joinAddress(" ", "Hà Nội", "Hà Nội")).isEqualTo("Hà Nội");
        assertThat(JobPostingParser.joinAddress(null, "", null)).isNull();
    }

    @Test
    void noJobPosting() {
        var doc = Jsoup.parse("<script type=application/ld+json>{bad json</script>");
        assertThat(JobPostingParser.parse("x", "u", doc)).isEmpty();
    }

    @Test
    void level() {
        assertThat(JobPostingParser.level("Java Intern", new IntNode(36))).isEqualTo(Job.Level.INTERN);
        assertThat(JobPostingParser.level("Developer", new IntNode(0))).isEqualTo(Job.Level.FRESHER);
        assertThat(JobPostingParser.level("Developer", new IntNode(36))).isNull();
        assertThat(JobPostingParser.level("R&D Senior Engineer", new IntNode(12))).isNull();
        assertThat(JobPostingParser.level("Trưởng nhóm QA", new IntNode(12))).isNull();
        assertThat(JobPostingParser.level("QC Tester", new IntNode(12))).isEqualTo(Job.Level.JUNIOR);
        assertThat(JobPostingParser.level("Developer", MissingNode.getInstance())).isNull();
    }
}
