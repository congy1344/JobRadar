"use client";

import Link from "next/link";
import { useState } from "react";
import { ApiError, errorText, explainMatch, type Explanation } from "@/lib/api";
import { expireSession, useToken } from "@/lib/auth";

export default function AiMatchButton({ jobId, jobTitle }: { jobId: number; jobTitle: string }) {
  const token = useToken();
  const [result, setResult] = useState<Explanation>();
  const [noCv, setNoCv] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function analyze() {
    if (!token) return;
    setError("");
    setNoCv(false);
    setBusy(true);
    try {
      setResult(await explainMatch(token, jobId));
    } catch (cause) {
      if (cause instanceof ApiError && cause.status === 404) {
        setNoCv(true);
      } else {
        expireSession(cause, token);
        setError(errorText(cause));
      }
    } finally {
      setBusy(false);
    }
  }

  return <section className="glass tile ai-coach">
    <div className="ai-coach-head">
      <div>
        <span className="ai-badge">AI · Gemini</span>
        <h2>Phân tích độ phù hợp CV bằng AI</h2>
      </div>
      {token && !result && <button type="button" className="primary" onClick={analyze} disabled={busy}
        aria-label={`Phân tích độ phù hợp CV với ${jobTitle}`}>
        {busy ? "Đang phân tích bằng AI…" : "Phân tích CV với tin này"}
      </button>}
      {result && <span className="ai-score-pill">{result.score}% phù hợp</span>}
    </div>

    {token === null && <div className="ai-coach-prompt">
      <p>Đăng nhập và tải CV PDF để AI chấm điểm độ phù hợp, chỉ ra kỹ năng còn thiếu và gợi ý sửa CV cho vị trí này.</p>
      <div className="actions">
        <Link className="primary" href="/login">Đăng nhập để dùng AI</Link>
        <Link href="/cv">Tải CV lên</Link>
      </div>
    </div>}

    {noCv && <p className="notice">Bạn chưa tải CV lên. <Link href="/cv">Tải CV ngay →</Link></p>}
    {error && <p className="notice" role="alert">{error}</p>}

    <div aria-live="polite">
      {result && <div className="ai-coach-result">
        <p className="ai-summary">{result.summary}</p>
        <div className="ai-columns">
          <CoachList title="Kỹ năng phù hợp" items={result.matchedSkills}/>
          <CoachList title="Kỹ năng còn thiếu" items={result.missingSkills}/>
          <CoachList title="Gợi ý chỉnh sửa CV" items={result.cvSuggestions}/>
        </div>
      </div>}
    </div>
  </section>;
}

function CoachList({ title, items }: { title: string; items: string[] }) {
  return <section className="ai-list-card">
    <h3>{title}</h3>
    {items.length ? <ul>{items.map((item, i) => <li key={i}>{item}</li>)}</ul> : <p>Không có mục nào.</p>}
  </section>;
}
