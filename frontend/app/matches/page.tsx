"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { ApiError, errorText, explainMatch, getMatches, levels, type Explanation, type Match } from "@/lib/api";
import { expireSession, useRequiredToken } from "@/lib/auth";

export default function MatchesPage() {
  const token = useRequiredToken();
  const [level, setLevel] = useState("");
  return <><h1>Việc phù hợp với CV</h1>{token ? <div className="search-layout">
    <div className="panel">
      <fieldset className="level-filter">
        <legend>Cấp bậc</legend>
        <div className="level-track">
          {["", ...levels].map(l => <label key={l}>
            <input type="radio" name="match-level" value={l} checked={l === level} onChange={() => setLevel(l)}/>
            <span data-level={l}>{l ? l[0] + l.slice(1).toLowerCase() : "Tất cả"}</span>
          </label>)}
        </div>
      </fieldset>
    </div>
    <MatchList key={token + level} token={token} level={level}/>
  </div> : <p role="status">Đang kiểm tra tài khoản…</p>}</>;
}

function MatchList({ token, level }: { token: string; level: string }) {
  const [matches, setMatches] = useState<Match[]>();
  const [noCv, setNoCv] = useState(false);
  const [error, setError] = useState("");
  useEffect(() => {
    let active = true;
    getMatches(token, level).then(list => { if (active) setMatches(list); }).catch(cause => {
      if (!active) return;
      if (cause instanceof ApiError && cause.status === 404) setNoCv(true);
      else { expireSession(cause, token); setError(errorText(cause)); }
    });
    return () => { active = false; };
  }, [token, level]);
  if (noCv) return <p className="notice">Bạn cần <Link href="/cv">tải CV lên</Link> để xem việc phù hợp.</p>;
  if (error) return <p role="alert" className="notice">{error}</p>;
  if (!matches) return <p role="status">Đang tìm việc phù hợp…</p>;
  if (!matches.length) return <p className="notice">Chưa có việc phù hợp với bộ lọc này.</p>;
  return <section><h2>{matches.length} việc làm</h2>{matches.map(match =>
    <MatchCard key={match.job.id} match={match} token={token}/>)}</section>;
}

function MatchCard({ match: { job, score }, token }: { match: Match; token: string }) {
  const [result, setResult] = useState<Explanation>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function explain() {
    setError(""); setBusy(true);
    try { setResult(await explainMatch(token, job.id)); }
    catch (cause) { expireSession(cause, token); setError(errorText(cause)); }
    finally { setBusy(false); }
  }
  return <article className="match">
    <div className="tile match-score"><strong>{score}%</strong> khớp</div>
    <div className="glass tile"><p className="company">{job.company}</p>
      <h3><Link href={`/jobs/${job.id}`}>{job.title}</Link></h3></div>
    <div className="glass tile explanation">
      {!result && <button onClick={explain} disabled={busy} aria-label={`Giải thích độ phù hợp với ${job.title}`}>
        {busy ? "Đang phân tích…" : "Giải thích"}</button>}
      {error && <p role="alert">{error}</p>}
      <div aria-live="polite">{result && <>
        <p>{result.summary}</p>
        <Details title="Kỹ năng phù hợp" items={result.matchedSkills}/>
        <Details title="Kỹ năng còn thiếu" items={result.missingSkills}/>
        <Details title="Gợi ý chỉnh sửa CV" items={result.cvSuggestions}/>
      </>}</div>
    </div>
  </article>;
}

function Details({ title, items }: { title: string; items: string[] }) {
  return <section><h4>{title}</h4>{items.length
    ? <ul>{items.map((item, i) => <li key={i}>{item}</li>)}</ul>
    : <p>Không có mục nào.</p>}</section>;
}
