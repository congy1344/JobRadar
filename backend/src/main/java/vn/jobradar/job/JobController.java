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
                            @PageableDefault(size = 20, sort = "postedAt", direction = Sort.Direction.DESC) Pageable page) {
        return jobs.findAll(JobRepository.filter(level, district, minSalary, q), page);
    }

    @GetMapping("/{id}")
    public Job get(@PathVariable Long id) {
        return jobs.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
