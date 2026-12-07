import type { CSSProperties } from "react";
import Link from "next/link";
import type { Job } from "@/lib/api";
import { date, salary } from "@/lib/format";
import { IconClock, IconMapPin } from "./Icons";

export function Skills({ skills, max }: Pick<Job, "skills"> & { max?: number }) {
  const visible = max && skills.length > max ? skills.slice(0, max) : skills;
  const hidden = max && skills.length > max ? skills.length - max : 0;
  return skills.length > 0 && <ul className="skills" aria-label="Kỹ năng">
    {visible.map((skill, i) => <li key={i} title={skill}>{skill}</li>)}
    {hidden > 0 && <li className="skill-more">+{hidden}</li>}
  </ul>;
}

export default function JobCard({ job, index }: { job: Job; index: number }) {
  return <article className="glass card" style={{ "--i": Math.min(index, 11) } as CSSProperties}>
    <div className="card-body">
      <div className="card-meta">
        <span>{job.company || "Chưa rõ công ty"}</span>
        <span className="meta-icon"><IconMapPin size={14}/>{job.district || "Chưa rõ khu vực"}</span>
      </div>
      <h3><Link href={`/jobs/${job.id}`}>{job.title}</Link></h3>
      <Skills skills={job.skills} max={4} />
      <div className="row"><b className="salary">{salary(job)}</b>
        <span className="level" data-level={job.level ?? "UNKNOWN"}>{job.level || "Chưa rõ cấp bậc"}</span></div>
      <footer>
        <span className="source-tag">{job.source}{job.employmentType ? ` · ${job.employmentType}` : ""}</span>
        <span className="meta-icon"><IconClock size={13}/>{date(job.postedAt)}</span>
      </footer>
    </div>
  </article>;
}
