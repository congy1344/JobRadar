package vn.jobradar.job;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Job {

    public enum Level { INTERN, FRESHER, JUNIOR }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String source;
    private String url;
    private String title;
    private String company;

    @Enumerated(EnumType.STRING)
    private Level level;

    private Long salaryMin;
    private Long salaryMax;
    private String district;
    private String address;
    @Transient
    private String region;
    private Double lat;
    private Double lng;

    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> skills = new ArrayList<>();

    private String description;
    private String employmentType;
    private Instant validThrough;
    private String experience;
    private String industry;
    private String companyLogo;
    private String companyUrl;
    private String benefits;
    private Instant postedAt;
    private Instant crawledAt = Instant.now();

    public Long getId() { return id; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }
    public Level getLevel() { return level; }
    public void setLevel(Level level) { this.level = level; }
    public Long getSalaryMin() { return salaryMin; }
    public void setSalaryMin(Long salaryMin) { this.salaryMin = salaryMin; }
    public Long getSalaryMax() { return salaryMax; }
    public void setSalaryMax(Long salaryMax) { this.salaryMax = salaryMax; }
    public String getDistrict() { return district; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public void setDistrict(String district) { this.district = district; }
    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }
    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
    public List<String> getSkills() { return skills; }
    public void setSkills(List<String> skills) { this.skills = skills; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getEmploymentType() { return employmentType; }
    public void setEmploymentType(String employmentType) { this.employmentType = employmentType; }
    public Instant getValidThrough() { return validThrough; }
    public void setValidThrough(Instant validThrough) { this.validThrough = validThrough; }
    public String getExperience() { return experience; }
    public void setExperience(String experience) { this.experience = experience; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getCompanyLogo() { return companyLogo; }
    public void setCompanyLogo(String companyLogo) { this.companyLogo = companyLogo; }
    public String getCompanyUrl() { return companyUrl; }
    public void setCompanyUrl(String companyUrl) { this.companyUrl = companyUrl; }
    public String getBenefits() { return benefits; }
    public void setBenefits(String benefits) { this.benefits = benefits; }
    public Instant getPostedAt() { return postedAt; }
    public void setPostedAt(Instant postedAt) { this.postedAt = postedAt; }
    public Instant getCrawledAt() { return crawledAt; }
    public void setCrawledAt(Instant crawledAt) { this.crawledAt = crawledAt; }
}
