package vn.jobradar.crawler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import vn.jobradar.job.Job;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Optional;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.regex.Pattern;

/**
 * Reads the schema.org JobPosting JSON-LD that both TopDev and ITviec embed in job pages.
 * One parser for every source: sources differ only in how job links are found.
 */
public final class JobPostingParser {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Pattern SENIOR = Pattern.compile("\\b(senior|sr|lead|leader|manager|principal|head|architect|truong)\\b");

    private JobPostingParser() {}

    public static Optional<Job> parse(String source, String url, Document doc) {
        for (var script : doc.select("script[type=application/ld+json]")) {
            JsonNode n;
            try {
                n = JSON.readTree(script.data());
            } catch (Exception e) {
                continue; // some pages carry other, malformed JSON-LD blocks
            }
            if ("JobPosting".equals(n.path("@type").asText())) return Optional.of(toJob(source, url, n));
        }
        return Optional.empty();
    }

    static Job toJob(String source, String url, JsonNode n) {
        var job = new Job();
        job.setSource(source);
        job.setUrl(url);
        job.setTitle(n.path("title").asText().trim());
        job.setCompany(text(n.path("hiringOrganization").path("name")));
        job.setDescription(Jsoup.parse(n.path("description").asText("")).text());

        String skills = n.path("skills").asText("");
        job.setSkills(Arrays.stream(skills.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());

        String posted = text(n.path("datePosted"));
        if (posted != null) job.setPostedAt(LocalDate.parse(posted.substring(0, 10)).atStartOfDay(VN).toInstant());

        // jobLocation is an object on TopDev, an array on ITviec
        JsonNode loc = n.path("jobLocation");
        if (loc.isArray()) loc = loc.path(0);
        var address = loc.path("address");
        String locality = text(address.path("addressLocality"));
        job.setDistrict(Normalizer.district(locality));
        job.setRegion(text(address.path("addressRegion")));
        job.setAddress(joinAddress(text(address.path("streetAddress")), locality, job.getRegion()));

        var salary = salary(n.path("baseSalary"));
        job.setSalaryMin(salary.min());
        job.setSalaryMax(salary.max());

        job.setLevel(level(job.getTitle(), n.path("experienceRequirements").path("monthsOfExperience")));
        return job;
    }

    static String joinAddress(String... parts) {
        String address = Stream.of(parts).filter(Objects::nonNull)
                .flatMap(part -> Arrays.stream(part.split(","))).map(String::trim).filter(s -> !s.isEmpty())
                .distinct().collect(Collectors.joining(", "));
        return address.isEmpty() ? null : address;
    }

    private static Normalizer.Salary salary(JsonNode base) {
        JsonNode v = base.path("value");
        long rate = "USD".equalsIgnoreCase(base.path("currency").asText()) ? Normalizer.USD_TO_VND : 1;
        if (v.has("minValue") || v.has("maxValue")) {
            return new Normalizer.Salary(amount(v.path("minValue"), rate), amount(v.path("maxValue"), rate));
        }
        return Normalizer.salary(text(v.path("value"))); // "Negotiable", "10 - 15 triệu", ...
    }

    private static Long amount(JsonNode n, long rate) {
        return n.isNumber() ? Math.round(n.asDouble() * rate) : null;
    }

    /** Title wins; otherwise fall back to required experience. Null = out of scope (mid/senior). */
    static Job.Level level(String title, JsonNode months) {
        var fromTitle = Normalizer.level(title);
        if (fromTitle != null || !months.isNumber()) return fromTitle;
        if (SENIOR.matcher(Normalizer.fold(title)).find()) return null; // "Senior X", even if it asks for 1 year

        int m = months.asInt();
        if (m == 0) return Job.Level.FRESHER;
        if (m <= 24) return Job.Level.JUNIOR;
        return null;
    }

    private static String text(JsonNode n) {
        return n.isMissingNode() || n.isNull() || n.asText().isBlank() ? null : n.asText().trim();
    }
}
