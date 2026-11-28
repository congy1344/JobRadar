package vn.jobradar.crawler;

import vn.jobradar.job.Job;

import java.text.Normalizer.Form;
import java.util.regex.Pattern;

/** Turns raw job-board text into the normalized fields stored on {@link Job}. */
public final class Normalizer {

    public record Salary(Long min, Long max) {
        static final Salary UNKNOWN = new Salary(null, null);
    }

    // ponytail: fixed rate, fetch a live rate if USD posts become common
    static final long USD_TO_VND = 25_000;

    private static final Pattern NUMBER = Pattern.compile("(\\d+(?:[.,]\\d+)?)");
    private static final Pattern DISTRICT_NUM = Pattern.compile("(?:quan|q\\.?|district)\\s*(\\d{1,2})\\b");

    private Normalizer() {}

    /**
     * "10 - 15 triệu", "Up to 20M", "Từ 8 triệu", "$500 - $1,000", "Thỏa thuận" → VND range.
     * One bound only: "up to/tới/đến" sets max, anything else sets min.
     */
    public static Salary salary(String raw) {
        if (raw == null) return Salary.UNKNOWN;
        String s = fold(raw);
        boolean usd = s.contains("$") || s.contains("usd");
        // drop thousands separators ("1,000", "15.000.000"); decimals like "12.5 triệu" stay
        s = s.replaceAll("(?<=\\d)[.,](?=\\d{3}\\b)", "");

        var m = NUMBER.matcher(s);
        Double a = null, b = null;
        if (m.find()) a = Double.parseDouble(m.group(1).replace(',', '.'));
        if (m.find()) b = Double.parseDouble(m.group(1).replace(',', '.'));
        if (a == null) return Salary.UNKNOWN;

        // VND is quoted in triệu ("15") or in full ("15000000")
        long unit = usd ? USD_TO_VND : a >= 10_000 ? 1 : 1_000_000;
        Long lo = Math.round(a * unit), hi = b == null ? null : Math.round(b * unit);
        if (hi == null && (s.contains("up to") || s.contains("toi") || s.contains("den"))) return new Salary(null, lo);
        return new Salary(lo, hi);
    }

    /** Level from the job title; null when it doesn't say. */
    public static Job.Level level(String title) {
        if (title == null) return null;
        String t = fold(title);
        if (t.contains("intern") || t.contains("thuc tap")) return Job.Level.INTERN;
        if (t.contains("fresher") || t.contains("moi tot nghiep")) return Job.Level.FRESHER;
        if (t.contains("junior")) return Job.Level.JUNIOR;
        return null;
    }

    /** "Q.1", "quận 1", "District 1" → "Quận 1". Named districts are kept as written. */
    public static String district(String raw) {
        if (raw == null || raw.isBlank()) return null;
        var m = DISTRICT_NUM.matcher(fold(raw));
        return m.find() ? "Quận " + Integer.parseInt(m.group(1)) : raw.trim();
    }

    /** Lowercase, strip Vietnamese diacritics. */
    static String fold(String s) {
        return java.text.Normalizer.normalize(s, Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'd')
                .toLowerCase();
    }
}
