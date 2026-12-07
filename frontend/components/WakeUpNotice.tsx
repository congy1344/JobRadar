"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { IconRefresh } from "./Icons";

const MAX_RETRIES = 4;
const RETRY_SECONDS = 5;

export default function WakeUpNotice({ message }: { message: string }) {
  const router = useRouter();
  const [attempt, setAttempt] = useState(0);
  const [secondsLeft, setSecondsLeft] = useState(RETRY_SECONDS);
  const autoRetrying = attempt < MAX_RETRIES;

  useEffect(() => {
    if (!autoRetrying) return;
    const timer = window.setTimeout(() => {
      if (secondsLeft <= 1) {
        setAttempt(a => a + 1);
        setSecondsLeft(RETRY_SECONDS);
        router.refresh();
      } else {
        setSecondsLeft(s => s - 1);
      }
    }, 1000);
    return () => window.clearTimeout(timer);
  }, [autoRetrying, router, secondsLeft]);

  function retryNow() {
    setSecondsLeft(RETRY_SECONDS);
    router.refresh();
  }

  return <div className="notice wake-notice" role="status" aria-busy={autoRetrying}>
    <div className="wake-head">
      <span className="wake-icon"><IconRefresh size={18} className={autoRetrying ? "spin" : undefined}/></span>
      <div>
        <strong>Máy chủ đang khởi động lại…</strong>
        <p>{message} Nếu máy chủ gói miễn phí vừa tạm nghỉ, trang sẽ tự tải lại sau vài giây.</p>
      </div>
    </div>
    <div className="wake-actions">
      <button type="button" className="primary" onClick={retryNow}>Thử lại ngay</button>
      {autoRetrying
        ? <small>Tự thử lại sau {secondsLeft}s ({attempt + 1}/{MAX_RETRIES})</small>
        : <small>Đã thử tự động {MAX_RETRIES} lần. Bấm &ldquo;Thử lại ngay&rdquo; khi sẵn sàng.</small>}
    </div>
  </div>;
}
