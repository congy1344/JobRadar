package vn.jobradar.job;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public interface JobRepository extends JpaRepository<Job, Long>, JpaSpecificationExecutor<Job> {

    Optional<Job> findByUrl(String url);

    @Query("select distinct j.district from Job j where j.district is not null and j.district <> '' order by j.district")
    List<String> findDistinctDistricts();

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
            if (district != null && !district.isBlank())
                p = cb.and(p, cb.equal(cb.lower(root.get("district")), district.toLowerCase(Locale.ROOT)));
            // salary_max null = "negotiable", keep those in
            if (minSalary != null) p = cb.and(p, cb.or(cb.isNull(root.get("salaryMax")),
                    cb.greaterThanOrEqualTo(root.get("salaryMax"), minSalary)));
            if (q != null && !q.isBlank()) {
                var escaped = q.toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");
                var like = "%" + escaped + "%";
                p = cb.and(p, cb.or(cb.like(cb.lower(root.get("title")), like, '\\'),
                        cb.like(cb.lower(root.get("company")), like, '\\')));
            }
            return p;
        };
    }
}
