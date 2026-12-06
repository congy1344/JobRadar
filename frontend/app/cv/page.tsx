"use client";

import Link from "next/link";
import { useEffect, useState, type FormEvent } from "react";
import { ApiError, deleteCv, errorText, getCv, uploadCv, type CvInfo } from "@/lib/api";
import { expireSession, useRequiredToken } from "@/lib/auth";
import { date } from "@/lib/format";

export default function CvPage() {
  const token = useRequiredToken();
  return <section className="panel workspace"><h1>CV của tôi</h1>{token ? <CvForm key={token} token={token}/>
    : <p role="status">Đang kiểm tra tài khoản…</p>}</section>;
}

function CvForm({ token }: { token: string }) {
  const [cv, setCv] = useState<CvInfo | null>();
  const [fileName, setFileName] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  useEffect(() => {
    let active = true;
    getCv(token).then(info => { if (active) setCv(info); }).catch(cause => {
      if (!active) return;
      if (cause instanceof ApiError && cause.status === 404) setCv(null);
      else { expireSession(cause, token); setError(errorText(cause)); }
    });
    return () => { active = false; };
  }, [token]);

  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const file = new FormData(form).get("file");
    if (!(file instanceof File)) return;
    setError(""); setNotice(""); setBusy(true);
    try {
      setCv(await uploadCv(token, file));
      form.reset();
      setFileName("");
      setNotice("Đã cập nhật CV.");
    } catch (cause) { expireSession(cause, token); setError(errorText(cause)); }
    finally { setBusy(false); }
  }

  async function remove() {
    setBusy(true); setError(""); setNotice("");
    try {
      await deleteCv(token);
      setCv(null);
      setNotice("Đã xóa CV.");
    } catch (cause) { expireSession(cause, token); setError(errorText(cause)); }
    finally { setBusy(false); }
  }

  return <div className="stack">
    {cv && <section><h2>{cv.filename}</h2>
      <p>Tải lên ngày {date(cv.uploadedAt)} · {cv.chars.toLocaleString("vi-VN")} ký tự</p>
      <div className="actions"><Link href="/matches">Xem việc phù hợp</Link>
        <button disabled={busy} onClick={remove}>Xóa CV</button></div></section>}
    {cv === null && <p>Bạn chưa có CV.</p>}
    {cv === undefined && !error && <p role="status">Đang tải CV…</p>}
    <form className="stack" onSubmit={upload}>
      <label>{cv ? "Chọn CV thay thế" : "Chọn CV để tải lên"} (PDF, tối đa 5 MB)
        <div className="file-picker">
          <input type="file" name="file" accept="application/pdf" required disabled={busy}
            onChange={e => setFileName(e.currentTarget.files?.[0]?.name || "")}/>
          <span className="file-picker-btn" aria-hidden="true">Chọn tệp PDF</span>
          <span className="file-picker-name">{fileName || "Chưa chọn tệp nào"}</span>
        </div></label>
      <button className="primary" disabled={busy || cv === undefined}>{busy ? "Đang xử lý…" : "Tải CV lên"}</button>
    </form>
    <p role="status">{notice}</p>{error && <p role="alert">{error}</p>}
  </div>;
}
