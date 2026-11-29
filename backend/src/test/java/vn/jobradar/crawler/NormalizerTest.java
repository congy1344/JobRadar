package vn.jobradar.crawler;

import org.junit.jupiter.api.Test;
import vn.jobradar.crawler.Normalizer.Salary;
import vn.jobradar.job.Job.Level;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NormalizerTest {

    @Test
    void recognisesItTitlesAndSpecificSkills() {
        for (String title : List.of("Java Intern", "Thực tập sinh ReactJS", "Kỹ sư công nghệ thông tin", "QC Tester",
                "Fresher .NET", "C# Intern", "C++ Intern", "IT Infrastructure Intern")) {
            assertThat(Normalizer.isIt(title, List.of())).as(title).isTrue();
        }
        assertThat(Normalizer.isIt("Thực tập sinh", List.of("IT Infrastructure", "SQL"))).isTrue();
    }

    @Test
    void rejectsUnrelatedFeaturedJobsAndPartialWords() {
        assertThat(Normalizer.isIt("NHÂN VIÊN THI CÔNG ĐIỆN NHẸ ELV", List.of("IT Infrastructure"))).isFalse();
        for (String title : List.of("CHUYÊN VIÊN KẾ TOÁN", "Chuyên viên thanh toán với Chủ đầu tư", "Retail audit")) {
            assertThat(Normalizer.isIt(title, List.of())).as(title).isFalse();
        }
    }

    @Test
    void salary() {
        assertThat(Normalizer.salary("10 - 15 triệu")).isEqualTo(new Salary(10_000_000L, 15_000_000L));
        assertThat(Normalizer.salary("Từ 8 triệu")).isEqualTo(new Salary(8_000_000L, null));
        assertThat(Normalizer.salary("Up to 20M")).isEqualTo(new Salary(null, 20_000_000L));
        assertThat(Normalizer.salary("Tới 12.5 triệu")).isEqualTo(new Salary(null, 12_500_000L));
        assertThat(Normalizer.salary("$500 - $1,000")).isEqualTo(new Salary(12_500_000L, 25_000_000L));
        assertThat(Normalizer.salary("5.000.000 - 7.000.000 VNĐ")).isEqualTo(new Salary(5_000_000L, 7_000_000L));
        assertThat(Normalizer.salary("Thỏa thuận")).isEqualTo(new Salary(null, null));
        assertThat(Normalizer.salary(null)).isEqualTo(new Salary(null, null));
    }

    @Test
    void level() {
        assertThat(Normalizer.level("Java Intern")).isEqualTo(Level.INTERN);
        assertThat(Normalizer.level("Thực tập sinh ReactJS")).isEqualTo(Level.INTERN);
        assertThat(Normalizer.level("Fresher Backend Developer")).isEqualTo(Level.FRESHER);
        assertThat(Normalizer.level("Junior NodeJS")).isEqualTo(Level.JUNIOR);
        assertThat(Normalizer.level("Senior Java")).isNull();
    }

    @Test
    void district() {
        assertThat(Normalizer.district("Q.1, TP.HCM")).isEqualTo("Quận 1");
        assertThat(Normalizer.district("Quận 10")).isEqualTo("Quận 10");
        assertThat(Normalizer.district("District 7, HCMC")).isEqualTo("Quận 7");
        assertThat(Normalizer.district(" Cầu Giấy ")).isEqualTo("Cầu Giấy");
        assertThat(Normalizer.district("")).isNull();
    }
}
