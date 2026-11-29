import type { CSSProperties } from "react";
import Link from "next/link";
import type { Job } from "@/lib/api";
import { date, salary } from "@/lib/format";

export function Skills({ skills }: Pick<Job, "skills">) {
  return skills.length > 0 && <ul className="skills" aria-label="Kỹ năng">
    {skills.map((skill, i) => <li key={i}>{skill}</li>)}
  </ul>;
}

export default function JobCard({ job, index }: { job: Job; index: number }) {
  return <article className="glass card" style={{ "--i": Math.min(index, 11) } as CSSProperties}>
    <div className="card-body">
      <div className="card-meta"><span>{job.company || "Chưa rõ công ty"}</span>
        <span>{job.district || "Chưa rõ khu vực"}</span></div>
      <h3><Link href={`/jobs/${job.id}`}>{job.title}</Link></h3>
      <Skills skills={job.skills} />
      <div className="row"><b className="salary">{salary(job)}</b>
        <span className="level" data-level={job.level ?? "UNKNOWN"}>{job.level || "Chưa rõ cấp bậc"}</span></div>
      <footer><span>{job.source}</span><span>Ngày đăng {date(job.postedAt)}</span></footer>
    </div>
  </article>;
}
