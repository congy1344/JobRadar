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
export const date = (iso: string | null | undefined) => iso ? dateFormat.format(new Date(iso)) : "Chưa cập nhật";

export type DescriptionBlock =
  | { type: "heading"; text: string }
  | { type: "list"; items: string[] }
  | { type: "paragraph"; text: string };

export interface ParsedDescription {
  blocks: DescriptionBlock[];
  meta: {
    industry?: string;
    experience?: string;
    employmentType?: string;
  };
}

const META_LABELS = ["Ngành nghề", "Kinh nghiệm", "Cấp bậc", "Hình thức", "Địa điểm"] as const;
const GARBAGE_VALUE = /^(?:null(?:\s+năm)?|chưa cập nhật|n\/a|-+)$/i;
const SECTION_HEADING = /^(?:mô tả công việc|yêu cầu công việc|yêu cầu ứng viên|trách nhiệm công việc|quyền lợi|phúc lợi|hồ sơ ứng tuyển|địa điểm làm việc|thời gian làm việc|job description|responsibilities|requirements|qualifications|benefits)\s*:?$/i;

function cleanMetaValue(raw: string): string | undefined {
  const cleaned = raw.replace(/\s*,\s*/g, ", ").replace(/\s+/g, " ").trim();
  if (!cleaned || GARBAGE_VALUE.test(cleaned)) return undefined;
  return cleaned;
}

function stripTrailingMeta(raw: string): { cleanText: string; meta: ParsedDescription["meta"] } {
  const tailMatch = raw.match(/(?:^|\s+)(Ngành nghề\s*:[\s\S]*)$/i);
  if (!tailMatch || tailMatch.index === undefined) return { cleanText: raw, meta: {} };

  const tail = tailMatch[1];
  const labelAlt = META_LABELS.join("|");
  const fieldRe = new RegExp(`(${labelAlt})\\s*:\\s*([\\s\\S]*?)(?=(?:\\s+(?:${labelAlt})\\s*:)|$)`, "gi");
  const fields: Record<string, string> = {};
  let count = 0;
  for (const match of tail.matchAll(fieldRe)) {
    count++;
    const label = META_LABELS.find(l => l.toLowerCase() === match[1].trim().toLowerCase());
    const value = cleanMetaValue(match[2]);
    if (label && value && !fields[label]) fields[label] = value;
  }
  if (count < 2) return { cleanText: raw, meta: {} };

  const cleanText = raw.slice(0, tailMatch.index).trim();
  return {
    cleanText,
    meta: {
      industry: fields["Ngành nghề"],
      experience: fields["Kinh nghiệm"],
      employmentType: fields["Hình thức"],
    },
  };
}

export function parseDescription(raw: string | null | undefined): ParsedDescription {
  if (!raw || !raw.trim()) return { blocks: [], meta: {} };
  const { cleanText, meta } = stripTrailingMeta(raw.trim());
  if (!cleanText) return { blocks: [], meta };

  // Legacy crawled rows have no line breaks: split before numbered sections like "1. Support ..." or "2. Research ..."
  const prepared = cleanText.includes("\n")
    ? cleanText
    : cleanText.replace(/\s+(?=\d+\.\s+[A-ZÀ-Ỹ])/g, "\n\n");

  const lines = prepared.split(/\r?\n/);
  const blocks: DescriptionBlock[] = [];
  let listItems: string[] = [];
  let paraLines: string[] = [];

  const flushList = () => {
    if (listItems.length) {
      blocks.push({ type: "list", items: listItems });
      listItems = [];
    }
  };
  const flushPara = () => {
    if (paraLines.length) {
      blocks.push({ type: "paragraph", text: paraLines.join("\n") });
      paraLines = [];
    }
  };

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) {
      flushList();
      flushPara();
      continue;
    }
    if (line.startsWith("### ")) {
      flushList();
      flushPara();
      blocks.push({ type: "heading", text: line.slice(4).trim() });
      continue;
    }
    const bulletMatch = line.match(/^(?:[-•*–])\s+(.+)$/);
    if (bulletMatch) {
      flushPara();
      listItems.push(bulletMatch[1].trim());
      continue;
    }
    if (SECTION_HEADING.test(line)) {
      flushList();
      flushPara();
      blocks.push({ type: "heading", text: line.replace(/:$/, "").trim() });
      continue;
    }
    flushList();
    paraLines.push(line);
  }
  flushList();
  flushPara();

  return { blocks, meta };
}
