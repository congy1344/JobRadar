import Link from "next/link";
import JobCard from "@/components/JobCard";
import NearMe from "@/components/NearMe";
import { errorText, levels, searchJobs } from "@/lib/api";

type Params = Record<string, string | string[] | undefined>;

export default async function Home({ searchParams }: { searchParams: Promise<Params> }) {
  const raw = await searchParams;
  const query = new URLSearchParams();
  for (const key of ["q", "level", "district", "salaryMillions", "lat", "lng", "radiusKm", "page"]) {
    const value = raw[key];
    if (typeof value === "string" && value.trim()) query.set(key, value.trim());
  }
  const apiQuery = new URLSearchParams(query);
  const selectedLevel = levels.find(level => level === query.get("level")) ?? "";
  const minimum = query.get("salaryMillions");
  const activeFilterCount = ["q", "level", "district", "salaryMillions", "lat"].filter(k => query.has(k)).length;
  apiQuery.delete("salaryMillions");
  if (minimum) apiQuery.set("minSalary", String(Math.round(Number(minimum) * 1_000_000)));
  let result;
  let error;
  try { result = await searchJobs(apiQuery); }
  catch (cause) { error = errorText(cause); }

  function pageLink(page: number) {
    const params = new URLSearchParams(query);
    params.set("page", String(page));
    return "/?" + params;
  }
  return <>
    <div className="hero">
      <h1>Tìm việc IT</h1>
      <p className="readout" id="results">{result ? `${result.page.totalElements} việc làm` : "Kết quả tìm kiếm"}</p>
    </div>
    <div className="search-layout">
      <div className="filter-shell">
        <input type="checkbox" id="toggle-filters" className="filter-toggle"/>
        <label htmlFor="toggle-filters" className="glass filter-trigger">
          <span>Bộ lọc{activeFilterCount > 0 ? ` (${activeFilterCount})` : ""}</span>
          <span className="filter-chevron" aria-hidden="true">▾</span>
        </label>
        <form key={query.toString()} className="panel filters" action="/" method="get">
          <h2>Bộ lọc</h2>
          <label>Từ khóa<input type="search" name="q" placeholder="Vị trí hoặc công ty" defaultValue={query.get("q") || ""}/></label>
          <fieldset className="level-filter">
            <legend>Cấp bậc</legend>
            <div className="level-track">
              {["", ...levels].map(level => <label key={level}>
                <input type="radio" name="level" value={level} defaultChecked={level === selectedLevel}/>
                <span data-level={level}>{level ? level[0] + level.slice(1).toLowerCase() : "Tất cả"}</span>
              </label>)}
            </div>
          </fieldset>
          <label>Quận, huyện<input name="district" defaultValue={query.get("district") || ""} placeholder="Ví dụ: Quận 1"/></label>
          <label>Lương tối thiểu (triệu đồng)<input name="salaryMillions" type="number" min="0" step="0.000001" defaultValue={minimum || ""}/></label>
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
