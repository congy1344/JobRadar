package vn.jobradar.job;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface JobRepository extends JpaRepository<Job, Long>, JpaSpecificationExecutor<Job> {

    Optional<Job> findByUrl(String url);

    /** Every filter is optional; null means "don't filter". */
    static Specification<Job> filter(Job.Level level, String district, Long minSalary, String q) {
        return (root, query, cb) -> {
            var p = cb.conjunction();
            if (level != null) p = cb.and(p, cb.equal(root.get("level"), level));
            if (district != null) p = cb.and(p, cb.equal(root.get("district"), district));
            // salary_max null = "negotiable", keep those in
            if (minSalary != null) p = cb.and(p, cb.or(cb.isNull(root.get("salaryMax")),
                    cb.greaterThanOrEqualTo(root.get("salaryMax"), minSalary)));
            if (q != null && !q.isBlank()) {
                var like = "%" + q.toLowerCase() + "%";
                p = cb.and(p, cb.or(cb.like(cb.lower(root.get("title")), like),
                        cb.like(cb.lower(root.get("company")), like)));
            }
            return p;
        };
    }
}
