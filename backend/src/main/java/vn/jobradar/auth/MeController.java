package vn.jobradar.auth;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import vn.jobradar.job.Job;
import vn.jobradar.job.JobRepository;

import java.util.List;

@RestController
@RequestMapping("/api/me")
class MeController {
    record Profile(long id, String email) {}

    private final JdbcClient db;
    private final JobRepository jobs;

    MeController(JdbcClient db, JobRepository jobs) {
        this.db = db;
        this.jobs = jobs;
    }

    @GetMapping
    Profile me(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select id, email from app_user where id = ?").param(Long.parseLong(jwt.getSubject()))
                .query((rs, row) -> new Profile(rs.getLong(1), rs.getString(2))).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @GetMapping("/saved-jobs")
    List<Job> saved(@AuthenticationPrincipal Jwt jwt) {
        return jobs.savedBy(Long.parseLong(jwt.getSubject()));
    }

    @PutMapping("/saved-jobs/{jobId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(@AuthenticationPrincipal Jwt jwt, @PathVariable long jobId) {
        // The CTE distinguishes a missing job from a save that already exists.
        boolean exists = db.sql("""
                with target as (select id from job where id = ? for key share),
                saved as (insert into saved_job(user_id, job_id) select ?, id from target on conflict do nothing)
                select exists(select from target)
                """).param(jobId).param(Long.parseLong(jwt.getSubject())).query(Boolean.class).single();
        if (!exists) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @DeleteMapping("/saved-jobs/{jobId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long jobId) {
        db.sql("delete from saved_job where user_id = ? and job_id = ?")
                .param(Long.parseLong(jwt.getSubject())).param(jobId).update();
    }
}
