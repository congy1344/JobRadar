package vn.jobradar.match;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import vn.jobradar.job.Job;
import vn.jobradar.job.JobRepository;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/me")
class MatchController {
    record CvInfo(String filename, Instant uploadedAt, int chars) {}
    record Match(Job job, int score) {}
    record Ranked(long id, int score) {}
    record CvText(long id, String text, java.sql.Timestamp uploadedAt) {}

    private final JdbcClient db;
    private final JobRepository jobs;
    private final Voyage voyage;
    private final CvCoach coach;
    private final ObjectMapper json;
    private final DailyQuota explainQuota;

    MatchController(JdbcClient db, JobRepository jobs, Voyage voyage, CvCoach coach, ObjectMapper json,
                    @Value("${jobradar.anthropic.daily-limit:20}") int dailyLimit) {
        this.db = db;
        this.jobs = jobs;
        this.voyage = voyage;
        this.coach = coach;
        this.json = json;
        this.explainQuota = new DailyQuota(dailyLimit);
    }

    @GetMapping("/cv")
    CvInfo info(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select filename, uploaded_at, length(text) from cv where user_id = ?")
                .param(Long.parseLong(jwt.getSubject()))
                .query((rs, i) -> new CvInfo(rs.getString(1), rs.getTimestamp(2).toInstant(), rs.getInt(3)))
                .optional().orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Upload a CV first"));
    }

    // No @Transactional: the Voyage call must not hold a DB connection open.
    @PostMapping(value = "/cv", consumes = "multipart/form-data")
    public CvInfo upload(@AuthenticationPrincipal Jwt jwt, @RequestParam MultipartFile file) {
        voyage.requireEnabled();
        if (file.getSize() > 5 * 1024 * 1024) throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "Maximum size is 5 MB");
        long user = Long.parseLong(jwt.getSubject());
        try (var slot = busy.acquire(user)) {
            String text;
            try {
                text = pdfText(file.getBytes());
            } catch (IOException e) {
                throw new ResponseStatusException(BAD_REQUEST, "Could not read PDF", e);
            }
            if (text.codePointCount(0, text.length()) < 200)
                throw new ResponseStatusException(UNPROCESSABLE_ENTITY, "scanned PDFs are not supported");
            var embedding = voyage.embed(List.of(Voyage.trim(text, 16000)), "query").getFirst();
            // Atomic upsert + cache invalidation in a single statement so stale explanations cannot be read for a new CV.
            return db.sql("""
                    with saved as (
                        insert into cv(user_id, filename, text, embedding) values (?, ?, ?, ?::vector)
                        on conflict (user_id) do update set filename = excluded.filename, text = excluded.text,
                            embedding = excluded.embedding, uploaded_at = clock_timestamp()
                        returning id, filename, uploaded_at, length(text) as chars
                    ),
                    cleared as (
                        delete from match_explanation where cv_id in (select id from saved)
                    )
                    select filename, uploaded_at, chars from saved
                    """).param(user).param(Objects.requireNonNullElse(file.getOriginalFilename(), "CV.pdf"))
                    .param(text).param(embedding)
                    .query((rs, i) -> new CvInfo(rs.getString(1), rs.getTimestamp(2).toInstant(), rs.getInt(3)))
                    .single();
        }
    }

    @DeleteMapping("/cv")
    @ResponseStatus(NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt) {
        db.sql("delete from cv where user_id = ?").param(Long.parseLong(jwt.getSubject())).update();
    }

    @GetMapping("/matches")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Match> matches(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "20") int limit,
                               @RequestParam(required = false) Job.Level level) {
        voyage.requireEnabled();
        if (limit < 1) throw new ResponseStatusException(BAD_REQUEST, "Limit must be positive");
        var vector = db.sql("select embedding::text from cv where user_id = ?").param(Long.parseLong(jwt.getSubject()))
                .query(String.class).optional().orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Upload a CV first"));
        // Let the HNSW scan continue past filtered rows and the default 40 candidates.
        db.sql("set local hnsw.iterative_scan = strict_order").update();
        var query = db.sql("""
                select id, round((1 - (embedding <=> :vector::vector)) * 100)::int as score
                from job where embedding is not null
                """ + (level == null ? "" : " and level = :level")
                + " order by embedding <=> :vector::vector limit :limit")
                .param("vector", vector).param("limit", Math.min(limit, 50));
        if (level != null) query = query.param("level", level.name());
        var ranks = query.query((rs, i) -> new Ranked(rs.getLong(1), rs.getInt(2))).list();
        Map<Long, Job> byId = jobs.findAllById(ranks.stream().map(Ranked::id).toList()).stream()
                .collect(Collectors.toMap(Job::getId, j -> j));
        return ranks.stream().map(r -> new Match(byId.get(r.id()), r.score())).toList();
    }

    // No transaction or row lock around the Claude call (it can take tens of seconds).
    // The CV's uploaded_at acts as a version: a result computed for a CV replaced meanwhile is not cached.
    @PostMapping("/matches/{jobId}/explain")
    public CvCoach.Explanation explain(@AuthenticationPrincipal Jwt jwt, @PathVariable long jobId) throws JsonProcessingException {
        voyage.requireEnabled();
        coach.requireEnabled();
        long user = Long.parseLong(jwt.getSubject());
        var cv = db.sql("select id, text, uploaded_at from cv where user_id = ?").param(user)
                .query((rs, i) -> new CvText(rs.getLong(1), rs.getString(2), rs.getTimestamp(3))).optional()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Upload a CV first"));
        var cached = db.sql("select result::text from match_explanation where cv_id = ? and job_id = ?")
                .param(cv.id()).param(jobId).query(String.class).optional();
        if (cached.isPresent()) return json.readValue(cached.get(), CvCoach.Explanation.class);
        var job = jobs.findById(jobId).orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Job not found"));
        CvCoach.Explanation result;
        try (var slot = busy.acquire(user)) {
            explainQuota.consume(user);
            result = coach.explain(cv.text(), "Level: " + job.getLevel() + "\n" + JobEmbeddings.jobText(job));
        }
        db.sql("""
                insert into match_explanation(user_id, job_id, cv_id, result)
                select ?, ?, ?, ?::jsonb where exists (select 1 from cv where id = ? and uploaded_at = ?)
                on conflict do nothing
                """).param(user).param(jobId).param(cv.id()).param(json.writeValueAsString(result))
                .param(cv.id()).param(cv.uploadedAt()).update();
        return result;
    }

    /** At most 10 pages, parsed with a temp-file cache so a hostile PDF can't exhaust the heap. */
    static String pdfText(byte[] bytes) throws IOException {
        if (bytes.length < 4 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F')
            throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE, "Upload a PDF file");
        try (var pdf = Loader.loadPDF(bytes, "", null, null, MemoryUsageSetting.setupTempFileOnly().streamCache)) {
            var stripper = new PDFTextStripper();
            stripper.setEndPage(10); // a CV is 1-3 pages
            String text = stripper.getText(pdf).replace("\u0000", "").strip();
            return text.length() > 50_000 ? text.substring(0, 50_000) : text;
        }
    }

    /** One slow AI/PDF operation per user at a time; a second concurrent one gets 429. */
    static final class Busy {
        private final Set<Long> users = ConcurrentHashMap.newKeySet();

        Slot acquire(long user) {
            if (!users.add(user)) throw new ResponseStatusException(TOO_MANY_REQUESTS, "Another request is still running");
            return () -> users.remove(user);
        }

        interface Slot extends AutoCloseable { @Override void close(); }
    }

    /** Rolling 24-hour cap per user on uncached Claude explanations to bound API spend. */
    static final class DailyQuota {
        private static final Duration WINDOW = Duration.ofHours(24);
        private final int limit;
        private final ConcurrentHashMap<Long, Deque<Instant>> hits = new ConcurrentHashMap<>();

        DailyQuota(int limit) {
            this.limit = limit;
        }

        void consume(long user) {
            if (limit <= 0) return;
            var now = Instant.now();
            var cutoff = now.minus(WINDOW);
            var times = hits.computeIfAbsent(user, ignored -> new ArrayDeque<>());
            synchronized (times) {
                while (!times.isEmpty() && times.peekFirst().isBefore(cutoff)) times.removeFirst();
                if (times.size() >= limit)
                    throw new ResponseStatusException(TOO_MANY_REQUESTS, "Daily AI explanation limit reached");
                times.addLast(now);
            }
        }
    }

    private final Busy busy = new Busy();
}
