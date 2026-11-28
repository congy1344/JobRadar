package vn.jobradar.match;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/me")
class MatchController {
    record CvInfo(String filename, Instant uploadedAt, int chars) {}
    record Match(Job job, int score) {}
    record Ranked(long id, int score) {}
    record CvText(long id, String text) {}

    private final JdbcClient db;
    private final JobRepository jobs;
    private final Voyage voyage;
    private final CvCoach coach;
    private final ObjectMapper json;

    MatchController(JdbcClient db, JobRepository jobs, Voyage voyage, CvCoach coach, ObjectMapper json) {
        this.db = db;
        this.jobs = jobs;
        this.voyage = voyage;
        this.coach = coach;
        this.json = json;
    }

    @GetMapping("/cv")
    CvInfo info(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select filename, uploaded_at, length(text) from cv where user_id = ?")
                .param(Long.parseLong(jwt.getSubject()))
                .query((rs, i) -> new CvInfo(rs.getString(1), rs.getTimestamp(2).toInstant(), rs.getInt(3)))
                .optional().orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Upload a CV first"));
    }

    @PostMapping(value = "/cv", consumes = "multipart/form-data")
    @Transactional
    public CvInfo upload(@AuthenticationPrincipal Jwt jwt, @RequestParam MultipartFile file) {
        voyage.requireEnabled();
        if (file.getSize() > 5 * 1024 * 1024) throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "Maximum size is 5 MB");
        String text;
        try {
            var bytes = file.getBytes();
            if (bytes.length < 4 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F')
                throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE, "Upload a PDF file");
            try (var pdf = Loader.loadPDF(bytes)) {
                text = new PDFTextStripper().getText(pdf).replace("\u0000", "").strip();
            }
        } catch (IOException e) {
            throw new ResponseStatusException(BAD_REQUEST, "Could not read PDF", e);
        }
        if (text.codePointCount(0, text.length()) < 200)
            throw new ResponseStatusException(UNPROCESSABLE_ENTITY, "scanned PDFs are not supported");
        var embedding = voyage.embed(List.of(Voyage.trim(text, 16000)), "query").getFirst();
        long user = Long.parseLong(jwt.getSubject());
        db.sql("""
                insert into cv(user_id, filename, text, embedding) values (?, ?, ?, ?::vector)
                on conflict (user_id) do update set filename = excluded.filename, text = excluded.text,
                    embedding = excluded.embedding, uploaded_at = clock_timestamp()
                """).param(user).param(Objects.requireNonNullElse(file.getOriginalFilename(), "CV.pdf"))
                .param(text).param(embedding).update();
        db.sql("delete from match_explanation where user_id = ?").param(user).update();
        return info(jwt);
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

    @PostMapping("/matches/{jobId}/explain")
    @Transactional(rollbackFor = JsonProcessingException.class)
    public CvCoach.Explanation explain(@AuthenticationPrincipal Jwt jwt, @PathVariable long jobId) throws JsonProcessingException {
        voyage.requireEnabled();
        coach.requireEnabled();
        long user = Long.parseLong(jwt.getSubject());
        // Serialize cache misses with other explanations, CV replacement and deletion for this user.
        var cv = db.sql("select id, text from cv where user_id = ? for update").param(user)
                .query((rs, i) -> new CvText(rs.getLong(1), rs.getString(2))).optional()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Upload a CV first"));
        var cached = db.sql("select result::text from match_explanation where cv_id = ? and job_id = ?")
                .param(cv.id()).param(jobId).query(String.class).optional();
        if (cached.isPresent()) return json.readValue(cached.get(), CvCoach.Explanation.class);
        var job = jobs.findById(jobId).orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Job not found"));
        var result = coach.explain(cv.text(), "Level: " + job.getLevel() + "\n" + JobEmbeddings.jobText(job));
        db.sql("insert into match_explanation(user_id, job_id, cv_id, result) values (?, ?, ?, ?::jsonb)")
                .param(user).param(jobId).param(cv.id()).param(json.writeValueAsString(result)).update();
        return result;
    }
}
