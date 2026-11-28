import Link from "next/link";
import { notFound } from "next/navigation";
import { Skills } from "@/components/JobCard";
import SaveButton from "@/components/SaveButton";
import { ApiError, errorText, getJob } from "@/lib/api";
import { date, salary } from "@/lib/format";

export default async function Detail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  if (!/^\d+$/.test(id)) notFound();
  let job;
  try { job = await getJob(id); }
  catch (error) {
    if (error instanceof ApiError && [400, 404].includes(error.status)) notFound();
    return <><h1>Chi tiết việc làm</h1><p className="notice" role="alert">{errorText(error)}</p></>;
  }
  const fields = [
    ["Cấp bậc", job.level], ["Mức lương", salary(job)], ["Quận, huyện", job.district],
    ["Địa chỉ", job.address], ["Tọa độ", job.lat !== null && job.lng !== null ? `${job.lat}, ${job.lng}` : null],
    ["Nguồn tin", job.source], ["Ngày đăng", date(job.postedAt)], ["Ngày thu thập", date(job.crawledAt)],
  ];
  return <article className="detail">
    <Link href="/">← Tìm việc IT</Link>
    <h1>{job.title}</h1><p className="company">{job.company || "Chưa rõ công ty"}</p>
    <div className="actions">
      {/^https?:\/\//i.test(job.url) && <a className="primary" href={job.url} target="_blank" rel="noopener noreferrer">Xem tin gốc ↗</a>}
      <SaveButton id={job.id}/>
    </div>
    <dl>{fields.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value || "Chưa cập nhật"}</dd></div>)}</dl>
    <h2>Kỹ năng</h2>{job.skills.length ? <Skills skills={job.skills}/> : <p>Chưa cập nhật</p>}
    <h2>Mô tả công việc</h2><p className="description">{job.description || "Chưa có mô tả."}</p>
  </article>;
}
