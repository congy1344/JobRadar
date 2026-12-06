package vn.jobradar.crawler;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import vn.jobradar.job.Job;
import vn.jobradar.job.JobRepository;
import vn.jobradar.match.JobEmbeddings;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

@Service
public class CrawlService {

    /**
     * A job board: listing pages to scan, and the regex that finds job links in their raw HTML.
     * Raw HTML, not anchors: TopDev renders its list from embedded JSON.
     */
    record Source(String name, String baseUrl, List<String> listingUrls, Pattern jobLink) {}

    static final int PAGES = 3;

    static final List<Source> SOURCES = List.of(
            // job_levels_ids=1616 = "Thực tập, Mới tốt nghiệp"; page also mixes in featured jobs, the level filter drops them
            new Source("topdev", "https://topdev.vn",
                    pages("https://topdev.vn/jobs/search?job_levels_ids=1616&page=%d"),
                    Pattern.compile("https://topdev\\.vn/detail-jobs/[a-z0-9-]+-\\d{6,}")),
            // "CNTT - Phần mềm" category, all levels; the level filter keeps intern/fresher/junior.
            // ITviec was dropped: Cloudflare answers 403 to automated clients.
            new Source("careerviet", "https://careerviet.vn",
                    pages("https://careerviet.vn/viec-lam/cntt-phan-mem-c1-trang-%d-vi.html"),
                    Pattern.compile("/vi/tim-viec-lam/[a-zA-Z0-9.-]+\\.html")));

    private static final Logger log = LoggerFactory.getLogger(CrawlService.class);
    static final String USER_AGENT = "JobRadarBot/0.1 (personal job search project)";

    private final JobRepository jobs;
    private final Geocoder geocoder;
    private final JobEmbeddings embeddings;
    private final JdbcClient db;
    private final long delayMs;
    private final boolean runOnStartup;
    private final int retentionDays;
    private final AtomicBoolean crawling = new AtomicBoolean(false);

    // URLs already fetched and found out of scope, so we don't refetch them every run.
    // Bounded in-memory cache; reset if a long-running process accumulates too many rejected URLs.
    private static final int MAX_SKIPPED = 10_000;
    private final Set<String> skipped = ConcurrentHashMap.newKeySet();

    public CrawlService(JobRepository jobs, Geocoder geocoder, JobEmbeddings embeddings, JdbcClient db,
                        @Value("${jobradar.crawl.delay-ms:3000}") long delayMs,
                        @Value("${jobradar.crawl.run-on-startup:false}") boolean runOnStartup,
                        @Value("${jobradar.crawl.retention-days:30}") int retentionDays) {
        this.jobs = jobs;
        this.geocoder = geocoder;
        this.embeddings = embeddings;
        this.db = db;
        this.delayMs = delayMs;
        this.runOnStartup = runOnStartup;
        this.retentionDays = retentionDays;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onStartup() {
        if (runOnStartup) triggerAsync();
    }

    /** Starts an asynchronous crawl and embedding backfill if one is not already running. */
    public boolean triggerAsync() {
        if (!crawling.compareAndSet(false, true)) return false;
        Thread.ofVirtual().name("manual-crawl").start(() -> {
            try {
                crawlAll();
                embeddings.backfill();
            } finally {
                crawling.set(false);
            }
        });
        return true;
    }

    @Scheduled(cron = "${jobradar.crawl.cron:0 0 */6 * * *}", zone = "Asia/Ho_Chi_Minh")
    public synchronized void crawlAll() {
        for (var source : SOURCES) {
            try {
                crawl(source);
            } catch (Exception e) {
                log.error("crawl {} failed", source.name(), e); // one broken source must not stop the others
            }
        }
        pruneExpiredJobs();
    }

    private void pruneExpiredJobs() {
        if (retentionDays <= 0) return;
        try {
            int deleted = db.sql("""
                    delete from job
                    where coalesce(posted_at, crawled_at) < now() - make_interval(days => ?)
                      and not exists (select 1 from saved_job s where s.job_id = job.id)
                    """).param(retentionDays).update();
            if (deleted > 0) log.info("pruned {} expired jobs older than {} days", deleted, retentionDays);
        } catch (Exception e) {
            log.warn("prune expired jobs failed: {}", e.getMessage());
        }
    }

    void crawl(Source source) {
        Set<String> links = new LinkedHashSet<>();
        for (var listing : source.listingUrls()) {
            String html = fetch(listing).body();
            source.jobLink().matcher(html).results()
                    .map(m -> m.group().startsWith("/") ? source.baseUrl() + m.group() : m.group())
                    .forEach(links::add);
        }

        List<Job> added = new ArrayList<>();
        for (var url : links) {
            if (skipped.contains(url) || jobs.findByUrl(url).isPresent()) continue;
            try {
                var job = JobPostingParser.parse(source.name(), url, fetch(url).parse());
                if (job.isPresent() && job.get().getLevel() != null
                        && Normalizer.isIt(job.get().getTitle(), job.get().getSkills())) {
                    try {
                        geocoder.geocode(job.get());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        log.warn("Geocoding interrupted for {}", url);
                    } catch (Exception e) {
                        log.warn("Geocoding failed for {}: {}", url, e.getMessage());
                    }
                    added.add(jobs.save(job.get()));
                } else {
                    if (skipped.size() >= MAX_SKIPPED) skipped.clear();
                    skipped.add(url);
                }
            } catch (Exception e) {
                log.warn("skip {}: {}", url, e.getMessage());
            }
        }
        embeddings.embed(added);
        log.info("crawl {}: {} links, {} new jobs", source.name(), links.size(), added.size());
    }

    /** Polite GET: fixed delay before every request (= per-source rate limit, sources run one at a time), one retry. */
    private Connection.Response fetch(String url) {
        for (int attempt = 1; ; attempt++) {
            try {
                Thread.sleep(delayMs);
                return Jsoup.connect(url).userAgent(USER_AGENT).timeout(20_000).maxBodySize(0).execute();
            } catch (IOException e) {
                if (attempt == 2) throw new RuntimeException(url + ": " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
        }
    }

    private static List<String> pages(String pattern) {
        return IntStream.rangeClosed(1, PAGES).mapToObj(i -> pattern.formatted(i)).toList();
    }
}
