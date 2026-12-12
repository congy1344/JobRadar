"use client";

import WakeUpNotice from "@/components/WakeUpNotice";

export default function ErrorPage({
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <main>
      <WakeUpNotice message="Không thể kết nối tới máy chủ backend." onRetry={reset} />
    </main>
  );
}
