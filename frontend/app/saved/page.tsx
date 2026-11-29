"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import JobCard from "@/components/JobCard";
import { errorText, savedJobs, type Job } from "@/lib/api";
import { expireSession, useToken } from "@/lib/auth";

export default function SavedPage() {
  const token = useToken();
  const router = useRouter();
  useEffect(() => {
    if (token === null) router.replace("/login");
  }, [router, token]);
  return <section className="panel workspace"><h1>Tin đã lưu</h1>{token ? <SavedList key={token} token={token}/> : <p>Đang kiểm tra tài khoản…</p>}</section>;
}

function SavedList({ token }: { token: string }) {
  const [jobs, setJobs] = useState<Job[]>();
  const [error, setError] = useState("");
  useEffect(() => {
    let active = true;
    savedJobs(token).then(list => { if (active) setJobs(list); }).catch(cause => {
      if (active) { expireSession(cause, token); setError(errorText(cause)); }
    });
    return () => { active = false; };
  }, [token]);
  if (error) return <p className="notice" role="alert">{error}</p>;
  if (!jobs) return <p role="status">Đang tải tin đã lưu…</p>;
  if (!jobs.length) return <p className="notice">Bạn chưa lưu việc làm nào. <Link href="/">Tìm việc IT</Link></p>;
  return <section><h2>{jobs.length} việc làm</h2>{jobs.map((job, index) => <JobCard index={index} job={job} key={job.id}/>)}</section>;
}
