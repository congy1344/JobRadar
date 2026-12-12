"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { IconRefresh } from "./Icons";

const MAX_RETRIES = 10;
const RETRY_SECONDS = 6;

export default function WakeUpNotice({
  message,
  onRetry,
}: {
  message: string;
  onRetry?: () => void;
}) {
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
        onRetry?.();
        router.refresh();
      } else {
        setSecondsLeft(s => s - 1);
      }
    }, 1000);
    return () => window.clearTimeout(timer);
  }, [autoRetrying, onRetry, router, secondsLeft]);

  function retryNow() {
    setSecondsLeft(RETRY_SECONDS);
    onRetry?.();
    router.refresh();
  }

  return <div className="notice wake-notice" role="status" aria-busy={autoRetrying}>
    <div className="wake-head">
      <span className="wake-icon"><IconRefresh size={18} className={autoRetrying ? "spin" : undefined}/></span>
      <div>
        <strong>Máy chủ demo đang khởi động lại…</strong>
        <p>{message} Backend demo chạy trên gói miễn phí (Render Free) và tự tạm nghỉ sau 15 phút không có truy cập — lần mở đầu cần khoảng 30–60 giây để khởi động lại. Trang sẽ tự tải lại khi sẵn sàng, hoặc bạn có thể đợi vài giây rồi bấm &ldquo;Thử lại ngay&rdquo; / F5.</p>
      </div>
    </div>
    <div className="wake-actions">
      <button type="button" className="primary" onClick={retryNow}>Thử lại ngay</button>
      {autoRetrying
        ? <small>Tự thử lại sau {secondsLeft}s ({attempt + 1}/{MAX_RETRIES})</small>
        : <small>Đã thử tự động {MAX_RETRIES} lần. Vui lòng đợi thêm vài giây rồi bấm &ldquo;Thử lại ngay&rdquo; hoặc F5.</small>}
    </div>
  </div>;
}
