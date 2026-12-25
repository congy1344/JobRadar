"use client";

import { useEffect, useState } from "react";
import { IconRefresh } from "./Icons";

type SlowLoadHintProps = {
  delayMs?: number;
  message?: string;
};

/**
 * Displays a delayed cold-start notice while a server-rendered route waits on the Render Free backend.
 */
export default function SlowLoadHint({
  delayMs = 3500,
  message = "Backend demo chạy trên gói miễn phí (Render Free) và tự tạm nghỉ sau 15 phút không có truy cập nên lần mở đầu cần khoảng 30–60 giây để khởi động lại. Dữ liệu sẽ tự hiển thị ngay khi sẵn sàng.",
}: SlowLoadHintProps) {
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    const timer = window.setTimeout(() => setVisible(true), delayMs);
    return () => window.clearTimeout(timer);
  }, [delayMs]);

  if (!visible) return null;

  return (
    <div className="notice wake-notice slow-load-hint" role="status" aria-live="polite" aria-busy="true">
      <div className="wake-head">
        <span className="wake-icon" aria-hidden="true">
          <IconRefresh size={18} className="spin" />
        </span>
        <div>
          <strong>Đang đánh thức máy chủ demo…</strong>
          <p>{message}</p>
        </div>
      </div>
    </div>
  );
}
