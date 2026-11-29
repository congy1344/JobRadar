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
  return <article>
    <Link className="back" href="/">← Tìm việc IT</Link>
    <div className="bento">
      <section className="glass tile overview">
        <p className="company">{job.company || "Chưa rõ công ty"}</p>
        <h1>{job.title}</h1>
        <h2>Kỹ năng</h2>{job.skills.length ? <Skills skills={job.skills}/> : <p>Chưa cập nhật</p>}
      </section>
      <dl className="tile location">
        <div><dt>Quận, huyện</dt><dd>{job.district || "Chưa cập nhật"}</dd></div>
        <div><dt>Địa chỉ</dt><dd>{job.address || "Chưa cập nhật"}</dd></div>
        <div><dt>Tọa độ</dt><dd>{job.lat !== null && job.lng !== null ? `${job.lat}, ${job.lng}` : "Chưa cập nhật"}</dd></div>
      </dl>
      <dl className="tile compensation"><dt>Mức lương</dt><dd>{salary(job)}</dd></dl>
      <dl className="glass tile" data-level={job.level ?? "UNKNOWN"}><dt>Cấp bậc</dt><dd className="level" data-level={job.level ?? "UNKNOWN"}>{job.level || "Chưa cập nhật"}</dd></dl>
      <div className="glass tile publication">
        <dl>
          <div><dt>Nguồn tin</dt><dd>{job.source || "Chưa cập nhật"}</dd></div>
          <div><dt>Ngày đăng</dt><dd>{date(job.postedAt)}</dd></div>
          <div><dt>Ngày thu thập</dt><dd>{date(job.crawledAt)}</dd></div>
        </dl>
        <div className="actions">
          {/^https?:\/\//i.test(job.url) && <a className="primary" href={job.url} target="_blank" rel="noopener noreferrer">Xem tin gốc ↗</a>}
          <SaveButton id={job.id}/>
        </div>
      </div>
      <section className="glass tile description"><h2>Mô tả công việc</h2>
        <p>{job.description || "Chưa có mô tả."}</p></section>
    </div>
  </article>;
}
