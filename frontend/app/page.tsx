import Link from "next/link";
import JobCard from "@/components/JobCard";
import NearMe from "@/components/NearMe";
import { errorText, getFilterOptions, levels, searchJobs } from "@/lib/api";

type Params = Record<string, string | string[] | undefined>;

const QUICK_TAGS = ["Java", "React", "Python", "AI", "QA", ".NET"] as const;
const SALARY_PRESETS = [
  { value: "", label: "Tất cả" },
  { value: "5", label: "5+ triệu" },
  { value: "10", label: "10+ triệu" },
  { value: "15", label: "15+ triệu" },
  { value: "20", label: "20+ triệu" },
] as const;

export default async function Home({ searchParams }: { searchParams: Promise<Params> }) {
  const raw = await searchParams;
  const query = new URLSearchParams();
  for (const key of ["q", "level", "district", "salaryMillions", "lat", "lng", "radiusKm", "page"]) {
    const value = raw[key];
    if (typeof value === "string" && value.trim()) query.set(key, value.trim());
  }
  const apiQuery = new URLSearchParams(query);
  const selectedLevel = levels.find(level => level === query.get("level")) ?? "";
  const selectedDistrict = query.get("district") || "";
  const selectedQ = query.get("q") || "";
  const minimum = query.get("salaryMillions") || "";
  const activeFilterCount = ["q", "level", "district", "salaryMillions", "lat"].filter(k => query.has(k)).length;
  apiQuery.delete("salaryMillions");
  if (minimum) apiQuery.set("minSalary", String(Math.round(Number(minimum) * 1_000_000)));

  const [jobsRes, filtersRes] = await Promise.allSettled([searchJobs(apiQuery), getFilterOptions()]);
  const result = jobsRes.status === "fulfilled" ? jobsRes.value : undefined;
  const error = jobsRes.status === "rejected" ? errorText(jobsRes.reason) : undefined;
  const rawDistricts = filtersRes.status === "fulfilled" ? filtersRes.value.districts : [];
  const districtOptions = selectedDistrict && !rawDistricts.includes(selectedDistrict)
    ? [selectedDistrict, ...rawDistricts]
    : rawDistricts;
  const salaryOptions = minimum && !SALARY_PRESETS.some(s => s.value === minimum)
    ? [...SALARY_PRESETS, { value: minimum, label: `${minimum}+ triệu` }]
    : [...SALARY_PRESETS];

  function pageLink(page: number) {
    const params = new URLSearchParams(query);
    params.set("page", String(page));
    return "/?" + params;
  }
  function tagLink(tag: string) {
    const params = new URLSearchParams();
    if (selectedLevel) params.set("level", selectedLevel);
    params.set("q", tag);
    return "/?" + params;
  }
  return <>
    <div className="hero">
      <h1>Tìm việc IT</h1>
      <p className="readout" id="results">{result ? `${result.page.totalElements} việc làm` : "Kết quả tìm kiếm"}</p>
    </div>
    <aside className="glass ai-banner" aria-label="Tính năng AI so khớp CV">
      <div className="ai-banner-copy">
        <span className="ai-badge">AI · Gemini</span>
        <div>
          <strong>So khớp CV &amp; phân tích kỹ năng còn thiếu bằng AI</strong>
          <p>Tải CV PDF để xếp hạng việc phù hợp nhất và nhận gợi ý chỉnh sửa CV cho từng vị trí.</p>
        </div>
      </div>
      <div className="actions">
        <Link className="primary" href="/cv">Tải CV phân tích AI</Link>
        <Link className="ai-secondary" href="/matches">Xem việc phù hợp</Link>
      </div>
    </aside>
    <div className="search-layout">
      <div className="filter-shell">
        <input type="checkbox" id="toggle-filters" className="filter-toggle"/>
        <label htmlFor="toggle-filters" className="glass filter-trigger">
          <span>Bộ lọc{activeFilterCount > 0 ? ` (${activeFilterCount})` : ""}</span>
          <span className="filter-chevron" aria-hidden="true">▾</span>
        </label>
        <form key={query.toString()} className="panel filters" action="/" method="get">
          <h2>Bộ lọc</h2>
          <div className="keyword-group">
            <label>Từ khóa<input type="search" name="q" placeholder="Vị trí hoặc công ty" defaultValue={selectedQ}/></label>
            <div className="quick-tags" aria-label="Gợi ý kỹ năng phổ biến">
              {QUICK_TAGS.map(tag => <Link key={tag} href={tagLink(tag)}
                aria-current={selectedQ.toLowerCase() === tag.toLowerCase() ? "true" : undefined}>{tag}</Link>)}
            </div>
          </div>
          <fieldset className="level-filter">
            <legend>Cấp bậc</legend>
            <div className="level-track">
              {["", ...levels].map(level => <label key={level}>
                <input type="radio" name="level" value={level} defaultChecked={level === selectedLevel}/>
                <span data-level={level}>{level ? level[0] + level.slice(1).toLowerCase() : "Tất cả"}</span>
              </label>)}
            </div>
          </fieldset>
          <label>Khu vực
            <select name="district" defaultValue={selectedDistrict}>
              <option value="">Tất cả khu vực</option>
              {districtOptions.map(d => <option key={d} value={d}>{d}</option>)}
            </select>
          </label>
          <fieldset className="choice-filter">
            <legend>Mức lương tối thiểu</legend>
            <div className="choice-grid">
              {salaryOptions.map(opt => <label key={opt.value || "all"}>
                <input type="radio" name="salaryMillions" value={opt.value} defaultChecked={opt.value === minimum}/>
                <span>{opt.label}</span>
              </label>)}
            </div>
          </fieldset>
          <NearMe lat={query.get("lat") || ""} lng={query.get("lng") || ""} radius={query.get("radiusKm") || ""}/>
          <button className="primary">Tìm việc</button><Link href="/">Xóa bộ lọc</Link>
        </form>
      </div>
      <section aria-labelledby="results">
        {error && <p className="notice" role="alert">{error}</p>}
        {result && <>
          {!result.content.length && <p className="notice">Không có việc làm trên trang này. Hãy thử thay đổi bộ lọc.</p>}
          {result.content.map((job, index) => <JobCard index={index} key={job.id} job={job}/>)}
          {(result.page.totalPages > 1 || result.page.number > 0) && <nav className="pager" aria-label="Phân trang">
            {result.page.number > 0 && <Link href={pageLink(Math.max(0, Math.min(result.page.number, result.page.totalPages) - 1))}>← Trang trước</Link>}
            <span>Trang {result.page.number + 1}</span>
            {result.page.number + 1 < result.page.totalPages && <Link href={pageLink(result.page.number + 1)}>Trang sau →</Link>}
          </nav>}
        </>}
      </section>
    </div>
  </>;
}
