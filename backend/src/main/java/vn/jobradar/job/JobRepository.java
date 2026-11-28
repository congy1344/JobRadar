package vn.jobradar.job;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.List;

public interface JobRepository extends JpaRepository<Job, Long>, JpaSpecificationExecutor<Job> {

    Optional<Job> findByUrl(String url);

    @Query(value = """
            select j.* from saved_job s join job j on j.id = s.job_id
            where s.user_id = ?1 order by s.saved_at desc, j.id desc
            """, nativeQuery = true)
    List<Job> savedBy(long userId);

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
