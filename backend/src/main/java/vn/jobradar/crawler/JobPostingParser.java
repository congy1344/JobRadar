package vn.jobradar.crawler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Parser;
import vn.jobradar.job.Job;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Reads the schema.org JobPosting JSON-LD that job boards embed in job pages.
 * One parser for every source: sources differ only in how job links are found.
 */
public final class JobPostingParser {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Pattern SENIOR = Pattern.compile("\\b(senior|sr|lead|leader|manager|principal|head|architect|truong)\\b");
    private static final Pattern HTML_TAG = Pattern.compile("<[a-zA-Z!/][^>]*>");
    private static final Pattern ESCAPED_TAG = Pattern.compile("&lt;[a-zA-Z!/]");
    private static final Pattern LEADING_BULLET = Pattern.compile("^[\\-•*–+]+\\s*");
    private static final Pattern TRAILING_META_START = Pattern.compile(
            "(?is)(?:^|\\s+)(Ngành nghề\\s*:.*)$");
    private static final Pattern META_FIELD = Pattern.compile(
            "(?is)(Ngành nghề|Kinh nghiệm|Cấp bậc|Hình thức|Địa điểm)\\s*:\\s*(.*?)(?=(?:\\s+(?:Ngành nghề|Kinh nghiệm|Cấp bậc|Hình thức|Địa điểm)\\s*:)|$)");
    private static final Pattern GARBAGE_VALUE = Pattern.compile("(?i)^(?:null(?:\\s+năm)?|chưa cập nhật|n/a|-+)$");

    private static final Map<String, String> EMPLOYMENT_TYPES = Map.of(
            "FULL_TIME", "Toàn thời gian",
            "PART_TIME", "Bán thời gian",
            "INTERN", "Thực tập",
            "CONTRACTOR", "Hợp đồng",
            "TEMPORARY", "Hợp đồng"
    );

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

        JsonNode org = n.path("hiringOrganization");
        job.setCompany(text(org.path("name")));
        job.setCompanyLogo(httpUrl(org.path("logo").isObject() ? text(org.path("logo").path("url")) : text(org.path("logo"))));
        job.setCompanyUrl(httpUrl(text(org.path("sameAs"))));

        String rawDescription = formatHtml(text(n.path("description")));
        var parsedTail = extractTrailingMeta(rawDescription);
        String description = parsedTail.cleanText();

        description = appendSectionIfMissing(description, "Trách nhiệm công việc", formatHtml(text(n.path("responsibilities"))));
        description = appendSectionIfMissing(description, "Yêu cầu ứng viên", formatHtml(text(n.path("qualifications"))));
        job.setDescription(description);

        String skills = n.path("skills").asText("");
        job.setSkills(Arrays.stream(skills.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());

        job.setPostedAt(parseDate(text(n.path("datePosted"))));
        job.setValidThrough(parseDate(text(n.path("validThrough"))));

        String employment = employmentType(n.path("employmentType"));
        job.setEmploymentType(employment != null ? employment : parsedTail.fields().get("Hình thức"));

        String industry = joinTextList(n.path("industry"));
        job.setIndustry(industry != null ? industry : parsedTail.fields().get("Ngành nghề"));

        OptionalInt months = monthsOfExperience(n.path("experienceRequirements"));
        String experience = formatExperience(months);
        job.setExperience(experience != null ? experience : parsedTail.fields().get("Kinh nghiệm"));

        job.setBenefits(formatHtml(text(n.path("jobBenefits"))));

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

        job.setLevel(level(job.getTitle(), months));
        return job;
    }

    static String formatHtml(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String input = raw.trim();
        if (ESCAPED_TAG.matcher(input).find()) {
            input = Parser.unescapeEntities(input, false);
        }
        if (!HTML_TAG.matcher(input).find()) {
            return normalizePlainLines(input);
        }
        Document doc = Jsoup.parseBodyFragment(input);
        var out = new StringBuilder();
        appendNodes(doc.body().childNodes(), out, false);
        return normalizePlainLines(out.toString());
    }

    private static void appendNodes(List<Node> nodes, StringBuilder out, boolean inListItem) {
        for (Node node : nodes) {
            if (node instanceof TextNode textNode) {
                String chunk = textNode.getWholeText().replaceAll("[ \\t\\u00A0\\r\\n]+", " ");
                if (!chunk.isEmpty()) out.append(chunk);
            } else if (node instanceof Element el) {
                String tag = el.tagName().toLowerCase(Locale.ROOT);
                switch (tag) {
                    case "br" -> out.append('\n');
                    case "h1", "h2", "h3", "h4", "h5", "h6" -> {
                        String heading = normalizeInline(el.text());
                        if (!heading.isEmpty()) {
                            ensureBreak(out, 2);
                            out.append("### ").append(heading);
                            ensureBreak(out, 1);
                        }
                    }
                    case "li" -> {
                        StringBuilder item = new StringBuilder();
                        appendNodes(el.childNodes(), item, true);
                        String cleaned = cleanListItem(item.toString());
                        if (!cleaned.isEmpty()) {
                            ensureBreak(out, 1);
                            out.append("- ").append(cleaned);
                        }
                    }
                    case "ul", "ol" -> {
                        ensureBreak(out, inListItem ? 1 : 2);
                        appendNodes(el.childNodes(), out, inListItem);
                        ensureBreak(out, inListItem ? 1 : 2);
                    }
                    case "p", "div", "section", "article", "tr", "blockquote" -> {
                        int before = out.length();
                        ensureBreak(out, inListItem ? 1 : 2);
                        int start = out.length();
                        appendNodes(el.childNodes(), out, inListItem);
                        if (out.substring(start).isBlank()) {
                            out.setLength(before);
                        } else {
                            ensureBreak(out, inListItem ? 1 : 2);
                        }
                    }
                    case "td", "th" -> {
                        appendNodes(el.childNodes(), out, inListItem);
                        if (!out.isEmpty() && out.charAt(out.length() - 1) != ' ') out.append(' ');
                    }
                    default -> appendNodes(el.childNodes(), out, inListItem);
                }
            }
        }
    }

    private static String cleanListItem(String raw) {
        String normalized = normalizePlainLines(raw);
        if (normalized == null) return "";
        return LEADING_BULLET.matcher(normalized).replaceFirst("").strip();
    }

    private static void ensureBreak(StringBuilder out, int count) {
        if (out.isEmpty()) return;
        int existing = 0;
        for (int i = out.length() - 1; i >= 0 && out.charAt(i) == '\n'; i--) existing++;
        while (existing < count) {
            out.append('\n');
            existing++;
        }
    }

    private static String normalizeInline(String text) {
        return text == null ? "" : text.replaceAll("[ \\t\\u00A0\\r\\n]+", " ").strip();
    }

    private static String normalizePlainLines(String text) {
        String joined = Arrays.stream(text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1))
                .map(line -> line.replaceAll("[ \\t\\u00A0]+", " ").strip())
                .collect(Collectors.joining("\n"))
                .replaceAll("\n{3,}", "\n\n")
                .strip();
        return joined.isEmpty() ? null : joined;
    }

    private record TrailingMeta(String cleanText, Map<String, String> fields) {}

    private static TrailingMeta extractTrailingMeta(String description) {
        if (description == null || description.isBlank()) return new TrailingMeta(description, Map.of());
        Matcher tailMatcher = TRAILING_META_START.matcher(description);
        if (!tailMatcher.find()) return new TrailingMeta(description, Map.of());

        String tail = tailMatcher.group(1);
        Map<String, String> fields = new LinkedHashMap<>();
        Matcher fieldMatcher = META_FIELD.matcher(tail);
        int matches = 0;
        while (fieldMatcher.find()) {
            matches++;
            String label = canonicalMetaLabel(fieldMatcher.group(1));
            String value = cleanMetaValue(fieldMatcher.group(2));
            if (label != null && value != null) fields.putIfAbsent(label, value);
        }
        // Only strip when it genuinely looks like a CareerViet metadata footer (2+ structured labels).
        if (matches < 2) return new TrailingMeta(description, Map.of());
        String clean = description.substring(0, tailMatcher.start()).strip();
        return new TrailingMeta(clean.isEmpty() ? null : clean, fields);
    }

    private static String canonicalMetaLabel(String raw) {
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "ngành nghề" -> "Ngành nghề";
            case "kinh nghiệm" -> "Kinh nghiệm";
            case "cấp bậc" -> "Cấp bậc";
            case "hình thức" -> "Hình thức";
            case "địa điểm" -> "Địa điểm";
            default -> null;
        };
    }

    private static String cleanMetaValue(String raw) {
        if (raw == null) return null;
        String cleaned = raw.replaceAll("\\s*,\\s*", ", ").replaceAll("\\s+", " ").strip();
        if (cleaned.isEmpty() || GARBAGE_VALUE.matcher(cleaned).matches()) return null;
        return cleaned;
    }

    private static String appendSectionIfMissing(String base, String heading, String section) {
        if (section == null || section.isBlank()) return base;
        if (base == null || base.isBlank()) return "### " + heading + "\n" + section;
        if (base.contains(section)) return base;
        return base + "\n\n### " + heading + "\n" + section;
    }

    private static Instant parseDate(String raw) {
        if (raw == null || raw.length() < 10) return null;
        try {
            return LocalDate.parse(raw.substring(0, 10)).atStartOfDay(VN).toInstant();
        } catch (Exception e) {
            return null;
        }
    }

    private static String employmentType(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node.isArray()) {
            for (var item : node) addEmployment(item.asText(""), values);
        } else if (node.isTextual()) {
            for (String part : node.asText("").split(",")) addEmployment(part, values);
        }
        return values.isEmpty() ? null : values.stream().distinct().collect(Collectors.joining(", "));
    }

    private static void addEmployment(String raw, List<String> out) {
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (key.isEmpty() || "OTHER".equals(key)) return;
        out.add(EMPLOYMENT_TYPES.getOrDefault(key, raw.trim()));
    }

    private static String joinTextList(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node.isArray()) {
            for (var item : node) {
                String v = text(item);
                if (v != null) values.add(v);
            }
        } else {
            String v = text(node);
            if (v != null) values.add(v);
        }
        return values.isEmpty() ? null : values.stream().distinct().collect(Collectors.joining(", "));
    }

    private static OptionalInt monthsOfExperience(JsonNode expReq) {
        if (expReq.isTextual()) {
            String folded = Normalizer.fold(expReq.asText());
            if (folded.contains("no requirement") || folded.contains("khong yeu cau")) {
                return OptionalInt.of(0);
            }
            return OptionalInt.empty();
        }
        JsonNode months = expReq.path("monthsOfExperience");
        return months.isNumber() ? OptionalInt.of(months.asInt()) : OptionalInt.empty();
    }

    private static String formatExperience(OptionalInt months) {
        if (months.isEmpty()) return null;
        int m = months.getAsInt();
        if (m < 0) return null;
        if (m == 0) return "Không yêu cầu kinh nghiệm";
        if (m < 12) return m + " tháng";
        int years = m / 12;
        int rem = m % 12;
        return rem == 0 ? years + " năm" : years + " năm " + rem + " tháng";
    }

    private static String httpUrl(String value) {
        if (value == null) return null;
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://") ? value : null;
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
        return level(title, months.isNumber() ? OptionalInt.of(months.asInt()) : OptionalInt.empty());
    }

    private static Job.Level level(String title, OptionalInt months) {
        var fromTitle = Normalizer.level(title);
        if (fromTitle != null || months.isEmpty()) return fromTitle;
        if (SENIOR.matcher(Normalizer.fold(title)).find()) return null; // "Senior X", even if it asks for 1 year

        int m = months.getAsInt();
        if (m == 0) return Job.Level.FRESHER;
        if (m <= 24) return Job.Level.JUNIOR;
        return null;
    }

    private static String text(JsonNode n) {
        return n.isMissingNode() || n.isNull() || n.asText().isBlank() ? null : n.asText().trim();
    }
}
