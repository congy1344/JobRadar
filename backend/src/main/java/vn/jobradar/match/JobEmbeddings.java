package vn.jobradar.match;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import vn.jobradar.job.Job;
import vn.jobradar.job.JobRepository;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class JobEmbeddings {
    private static final Logger log = LoggerFactory.getLogger(JobEmbeddings.class);
    private final JdbcClient db;
    private final JobRepository jobs;
    private final Voyage voyage;

    JobEmbeddings(JdbcClient db, JobRepository jobs, Voyage voyage) {
        this.db = db;
        this.jobs = jobs;
        this.voyage = voyage;
    }

    static String jobText(Job job) {
        return Stream.of(job.getTitle(), job.getCompany(), String.join(", ", job.getSkills()), job.getDescription())
                .filter(Objects::nonNull).collect(Collectors.joining("\n"));
    }

    public void embed(List<Job> batch) {
        if (!voyage.enabled() || batch.isEmpty()) return;
        for (int from = 0; from < batch.size(); from += Voyage.BATCH) {
            var chunk = batch.subList(from, Math.min(from + Voyage.BATCH, batch.size()));
            try {
                var inputs = chunk.stream().map(j -> Voyage.trim(jobText(j), 8000)).toList();
                var vectors = voyage.embed(inputs, "document");
                for (int i = 0; i < chunk.size(); i++) {
                    db.sql("update job set embedding = ?::vector where id = ? and embedding is null")
                            .param(vectors.get(i)).param(chunk.get(i).getId()).update();
                }
            } catch (RuntimeException e) {
                log.warn("Could not embed {} jobs: {}", chunk.size(), e.getMessage());
            }
        }
    }

    @Scheduled(cron = "${jobradar.voyage.backfill-cron}")
    public void backfill() {
        if (!voyage.enabled()) return;
        var ids = db.sql("select id from job where embedding is null order by id limit ?")
                .param(Voyage.BATCH).query(Long.class).list();
        if (!ids.isEmpty()) embed(jobs.findAllById(ids));
    }
}
