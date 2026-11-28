"use client";

import { useEffect, useState } from "react";
import { errorText, savedJobs, setSaved } from "@/lib/api";
import { expireSession, useToken } from "@/lib/auth";

export default function SaveButton({ id }: { id: number }) {
  const token = useToken();
  return token && <Toggle key={token + ":" + id} token={token} id={id}/>;
}

function Toggle({ token, id }: { token: string; id: number }) {
  const [saved, setIsSaved] = useState<boolean>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  useEffect(() => {
    let active = true;
    savedJobs(token).then(list => {
      if (active) setIsSaved(list.some(job => job.id === id));
    }).catch(cause => {
      if (active) { expireSession(cause, token); setError(errorText(cause)); }
    });
    return () => { active = false; };
  }, [id, token]);

  async function toggle() {
    setBusy(true);
    setError("");
    try { await setSaved(id, !saved, token); setIsSaved(!saved); }
    catch (cause) { expireSession(cause, token); setError(errorText(cause)); }
    finally { setBusy(false); }
  }
  return <><button type="button" disabled={busy || saved === undefined} onClick={toggle}>
    {saved ? "Bỏ lưu tin" : "Lưu tin"}
  </button>{error && <span role="alert">{error}</span>}</>;
}
