import type { Job } from "./api";

const millions = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 3 });
export function salary({ salaryMin: min, salaryMax: max }: Job) {
  const format = (vnd: number) => millions.format(vnd / 1_000_000);
  if (min === null && max === null) return "Thỏa thuận";
  if (min === null) return `Đến ${format(max!)} triệu`;
  if (max === null) return `Từ ${format(min)} triệu`;
  return min === max ? `${format(min)} triệu` : `${format(min)}–${format(max)} triệu`;
}

const dateFormat = new Intl.DateTimeFormat("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" });
export const date = (iso: string | null) => iso ? dateFormat.format(new Date(iso)) : "Chưa cập nhật";
