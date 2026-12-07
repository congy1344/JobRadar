import Link from "next/link";
import { notFound } from "next/navigation";
import AiMatchButton from "@/components/AiMatchButton";
import { Skills } from "@/components/JobCard";
import SaveButton from "@/components/SaveButton";
import WakeUpNotice from "@/components/WakeUpNotice";
import { ApiError, errorText, getJob } from "@/lib/api";
import { date, parseDescription, salary, type DescriptionBlock } from "@/lib/format";

export const maxDuration = 60;

function RichBlocks({ blocks }: { blocks: DescriptionBlock[] }) {
  return <div className="desc-content">
    {blocks.map((block, index) => {
      if (block.type === "heading") return <h3 className="desc-heading" key={index}>{block.text}</h3>;
      if (block.type === "list") return <ul className="desc-list" key={index}>{block.items.map((item, i) => <li key={i}>{item}</li>)}</ul>;
      return <p key={index}>{block.text}</p>;
    })}
  </div>;
}

export default async function Detail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  if (!/^\d+$/.test(id)) notFound();
  let job;
  try { job = await getJob(id); }
  catch (error) {
    if (error instanceof ApiError && [400, 404].includes(error.status)) notFound();
    return <><h1>Chi tiết việc làm</h1><WakeUpNotice message={errorText(error)}/></>;
  }

  const parsedDescription = parseDescription(job.description);
  const parsedBenefits = parseDescription(job.benefits);
  const employmentType = job.employmentType || parsedDescription.meta.employmentType;
  const experience = job.experience || parsedDescription.meta.experience;
  const industry = job.industry || parsedDescription.meta.industry;
  const hasLogo = Boolean(job.companyLogo && /^https?:\/\//i.test(job.companyLogo));
  const hasCompanyUrl = Boolean(job.companyUrl && /^https?:\/\//i.test(job.companyUrl));

  return <article>
    <Link className="back" href="/">← Tìm việc IT</Link>
    <div className="bento">
      <section className="glass tile overview">
        <div className="company-header">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          {hasLogo && <img className="company-logo" src={job.companyLogo!} alt={job.company || "Logo công ty"}/>}
          <p className="company">
            {hasCompanyUrl
              ? <a href={job.companyUrl!} target="_blank" rel="noopener noreferrer">{job.company || "Trang công ty ↗"}</a>
              : (job.company || "Chưa rõ công ty")}
          </p>
        </div>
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
      <dl className="glass tile job-facts">
        <div><dt>Hình thức</dt><dd>{employmentType || "Chưa cập nhật"}</dd></div>
        <div><dt>Kinh nghiệm</dt><dd>{experience || "Chưa cập nhật"}</dd></div>
        <div><dt>Hạn nộp</dt><dd>{date(job.validThrough)}</dd></div>
        <div><dt>Ngành nghề</dt><dd>{industry || "Chưa cập nhật"}</dd></div>
      </dl>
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
      <AiMatchButton jobId={job.id} jobTitle={job.title}/>
      <section className="glass tile description"><h2>Mô tả công việc</h2>
        {parsedDescription.blocks.length ? <RichBlocks blocks={parsedDescription.blocks}/> : <p>Chưa có mô tả.</p>}</section>
      {parsedBenefits.blocks.length > 0 && <section className="glass tile description"><h2>Phúc lợi</h2>
        <RichBlocks blocks={parsedBenefits.blocks}/></section>}
    </div>
  </article>;
}
