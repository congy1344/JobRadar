import Link from "next/link";
import type { Job } from "@/lib/api";
import { date, salary } from "@/lib/format";

export function Skills({ skills }: Pick<Job, "skills">) {
  return skills.length > 0 && <ul className="skills" aria-label="Kỹ năng">
    {skills.map((skill, i) => <li key={i}>{skill}</li>)}
  </ul>;
}

export default function JobCard({ job }: { job: Job }) {
  return <article className="card">
    <div className="row"><span>{job.company || "Chưa rõ công ty"}</span><b className="salary">{salary(job)}</b></div>
    <h3><Link href={`/jobs/${job.id}`}>{job.title}</Link></h3>
    <p className="job-meta"><span className="level">{job.level || "Chưa rõ cấp bậc"}</span>
      <span>{job.district || "Chưa rõ khu vực"}</span>
    </p>
    <Skills skills={job.skills} />
    <footer><span>{job.source}</span><span>Ngày đăng {date(job.postedAt)}</span></footer>
  </article>;
}
