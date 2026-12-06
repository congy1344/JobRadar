package vn.jobradar.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import vn.jobradar.crawler.Normalizer;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    public record FilterOptions(List<String> districts) {}

    private static final int MAX_PAGE_SIZE = 50;
    private static final Set<String> SORTABLE = Set.of("postedAt", "crawledAt", "salaryMin", "salaryMax", "title", "id");

    private final JobRepository jobs;

    public JobController(JobRepository jobs) {
        this.jobs = jobs;
    }

    @GetMapping("/filters")
    public FilterOptions filters() {
        return new FilterOptions(jobs.findDistinctDistricts());
    }

    @GetMapping
    public Page<Job> search(@RequestParam(required = false) Job.Level level,
                            @RequestParam(required = false) String district,
                            @RequestParam(required = false) Long minSalary,
                            @RequestParam(required = false) String q,
                            @RequestParam(required = false) Double lat,
                            @RequestParam(required = false) Double lng,
                            @RequestParam(required = false) Double radiusKm,
                            @PageableDefault(size = 20, sort = "postedAt", direction = Sort.Direction.DESC) Pageable page) {
        for (var order : page.getSort()) {
            if (!SORTABLE.contains(order.getProperty()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported sort property");
        }
        var filters = JobRepository.filter(level, Normalizer.district(district), minSalary, q);
        if (lat != null || lng != null || radiusKm != null) {
            if (lat == null || lng == null || radiusKm == null || !Double.isFinite(lat) || Math.abs(lat) > 90
                    || !Double.isFinite(lng) || Math.abs(lng) > 180 || !Double.isFinite(radiusKm) || radiusKm < 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide valid lat, lng and radiusKm together");
            filters = filters.and((root, query, cb) -> cb.le(cb.function("distance_km", Double.class,
                    root.get("lat"), root.get("lng"), cb.literal(lat), cb.literal(lng)), radiusKm));
        }
        var clamped = PageRequest.of(page.getPageNumber(), Math.min(page.getPageSize(), MAX_PAGE_SIZE), page.getSort());
        return jobs.findAll(filters, clamped);
    }

    @GetMapping("/{id}")
    public Job get(@PathVariable Long id) {
        return jobs.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
