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
        assertThat(job.getValidThrough()).isEqualTo(Instant.parse("2026-12-15T17:00:00Z"));
        assertThat(job.getIndustry()).isEqualTo("Information Technology");
        assertThat(job.getExperience()).isEqualTo("2 năm");
        assertThat(job.getCompanyLogo()).isEqualTo("https://assets.saramin.vn/images/2022/03/11/TopDev-GlobalTech-Logo-1646984495.png");
        assertThat(job.getCompanyUrl()).isEqualTo("https://topdev.vn/companies/globaltech-92833");
    }

    @Test
    void formatsHtmlSectionsListsAndStripsCareerVietTail() {
        String jsonLd = """
                {
                  "@type": "JobPosting",
                  "title": "AI Intern",
                  "datePosted": "2026-12-01",
                  "validThrough": "2026-12-31",
                  "employmentType": ["FULL_TIME", "INTERN", "OTHER"],
                  "industry": "CNTT - Phần mềm",
                  "jobBenefits": "<ul><li>Laptop cấp sẵn</li><li>Trợ cấp thực tập</li></ul>",
                  "description": "<h3>1. Support AI Project Implementation</h3><ul><li>Assist in tracking projects</li><li>• Prepare docs<br>and reports</li></ul><p>Ngành nghề: Mới tốt nghiệp / Thực tập, CNTT - Phần mềm Kinh nghiệm: null Năm Cấp bậc: Sinh viên/ Thực tập sinh Hình thức: Nhân viên chính thức , Thực tập Địa điểm: Hồ Chí Minh</p>"
                }
                """;
        var doc = Jsoup.parse("<script type='application/ld+json'>" + jsonLd + "</script>");
        var job = JobPostingParser.parse("careerviet", "https://careerviet.vn/job/1.html", doc).orElseThrow();

        assertThat(job.getDescription()).isEqualTo("""
                ### 1. Support AI Project Implementation

                - Assist in tracking projects
                - Prepare docs
                and reports""");
        assertThat(job.getEmploymentType()).isEqualTo("Toàn thời gian, Thực tập");
        assertThat(job.getIndustry()).isEqualTo("CNTT - Phần mềm");
        assertThat(job.getExperience()).isNull();
        assertThat(job.getBenefits()).isEqualTo("- Laptop cấp sẵn\n- Trợ cấp thực tập");
        assertThat(job.getValidThrough()).isEqualTo(Instant.parse("2026-12-30T17:00:00Z"));
    }

    @Test
    void handlesCareerLinkTextualNoRequirementsExperience() {
        String jsonLd = """
                {
                  "@type": "JobPosting",
                  "title": "Software Developer",
                  "experienceRequirements": "no requirements",
                  "description": "<p>Join our engineering team.</p>"
                }
                """;
        var doc = Jsoup.parse("<script type='application/ld+json'>" + jsonLd + "</script>");
        var job = JobPostingParser.parse("careerlink", "https://www.careerlink.vn/tim-viec-lam/dev/1", doc).orElseThrow();
        assertThat(job.getLevel()).isEqualTo(Job.Level.FRESHER);
        assertThat(job.getExperience()).isEqualTo("Không yêu cầu kinh nghiệm");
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
