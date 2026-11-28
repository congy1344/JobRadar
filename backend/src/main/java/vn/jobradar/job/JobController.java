package vn.jobradar.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobRepository jobs;

    public JobController(JobRepository jobs) {
        this.jobs = jobs;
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
        var filters = JobRepository.filter(level, district, minSalary, q);
        if (lat != null || lng != null || radiusKm != null) {
            if (lat == null || lng == null || radiusKm == null || !Double.isFinite(lat) || Math.abs(lat) > 90
                    || !Double.isFinite(lng) || Math.abs(lng) > 180 || !Double.isFinite(radiusKm) || radiusKm < 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide valid lat, lng and radiusKm together");
            filters = filters.and((root, query, cb) -> cb.le(cb.function("distance_km", Double.class,
                    root.get("lat"), root.get("lng"), cb.literal(lat), cb.literal(lng)), radiusKm));
        }
        return jobs.findAll(filters, page);
    }

    @GetMapping("/{id}")
    public Job get(@PathVariable Long id) {
        return jobs.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
