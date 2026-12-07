export const levels = ["INTERN", "FRESHER", "JUNIOR"] as const;
export type Level = (typeof levels)[number];

export interface Job {
  id: number;
  title: string;
  url: string;
  source: string;
  company: string | null;
  level: Level | null;
  salaryMin: number | null;
  salaryMax: number | null;
  address: string | null;
  district: string | null;
  lat: number | null;
  lng: number | null;
  skills: string[];
  description: string | null;
  employmentType?: string | null;
  validThrough?: string | null;
  experience?: string | null;
  industry?: string | null;
  companyLogo?: string | null;
  companyUrl?: string | null;
  benefits?: string | null;
  postedAt: string | null;
  crawledAt: string;
}

export interface JobPage {
  content: Job[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
}

export interface FilterOptions {
  districts: string[];
}

export class ApiError extends Error {
  constructor(public status: number, public detail?: string) { super(`HTTP ${status}`); }
}

export function errorText(error: unknown) {
  if (error instanceof ApiError) {
    switch (error.status) {
      case 413: return "Tệp vượt quá giới hạn 5 MB.";
      case 415: return "Vui lòng chọn tệp PDF.";
      case 422: return "CV cần ít nhất 200 ký tự văn bản. Hệ thống chưa hỗ trợ PDF dạng ảnh quét.";
      case 429: return "Bạn đang thao tác quá nhanh hoặc đã đạt giới hạn lượt dùng hôm nay. Vui lòng thử lại sau.";
      case 502: return error.detail
        ? `Dịch vụ AI chưa xử lý được yêu cầu (${error.detail}). Vui lòng thử lại.`
        : "Dịch vụ AI chưa xử lý được yêu cầu. Vui lòng thử lại.";
      case 503: return "Tính năng AI chưa được cấu hình.";
    }
  }
  if (error instanceof ApiError && error.status === 400) return "Thông tin chưa hợp lệ. Vui lòng kiểm tra lại.";
  return "Chưa thể tải dữ liệu. Vui lòng kiểm tra kết nối và thử lại.";
}

async function request(path: string, init?: RequestInit): Promise<Response> {
  const server = typeof window === "undefined" ? process.env.API_URL : undefined;
  const base = server || process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  const response = await fetch(base.replace(/\/$/, "") + "/api" + path, {
    cache: "no-store", signal: AbortSignal.timeout(45000), ...init,
  });
  if (!response.ok) {
    let detail: string | undefined;
    try {
      const payload = await response.json();
      if (payload && typeof payload.detail === "string" && payload.detail.trim()) {
        detail = payload.detail.trim();
      }
    } catch { /* ignore non-JSON errors */ }
    throw new ApiError(response.status, detail);
  }
  return response;
}

async function json<T>(path: string, init?: RequestInit): Promise<T> {
  return (await request(path, init)).json();
}

const bearer = (token: string) => ({ Authorization: "Bearer " + token });

export interface CvInfo { filename: string; uploadedAt: string; chars: number }
export interface Match { job: Job; score: number }
export interface Explanation {
  score: number;
  matchedSkills: string[];
  missingSkills: string[];
  cvSuggestions: string[];
  summary: string;
}

export const getCv = (token: string) => json<CvInfo>("/me/cv", { headers: bearer(token) });
export const deleteCv = (token: string) => request("/me/cv", { method: "DELETE", headers: bearer(token) });
export function uploadCv(token: string, file: File) {
  const body = new FormData();
  body.append("file", file);
  return json<CvInfo>("/me/cv", {
    method: "POST", headers: bearer(token), body, signal: AbortSignal.timeout(90000),
  });
}
export const getMatches = (token: string, level: string) => json<Match[]>(
  "/me/matches" + (level ? "?level=" + encodeURIComponent(level) : ""), { headers: bearer(token) });
export const explainMatch = (token: string, id: number) => json<Explanation>(
  "/me/matches/" + id + "/explain", { method: "POST", headers: bearer(token), signal: AbortSignal.timeout(600000) });

export const searchJobs = (query: URLSearchParams) => json<JobPage>("/jobs?" + query);
export const getFilterOptions = () => json<FilterOptions>("/jobs/filters");
export const getJob = (id: string) => json<Job>("/jobs/" + encodeURIComponent(id));
export const getProfile = (token: string) =>
  json<{ id: number; email: string }>("/me", { headers: bearer(token) });
export const savedJobs = (token: string) => json<Job[]>("/me/saved-jobs", { headers: bearer(token) });
export const setSaved = (id: number, saved: boolean, token: string) =>
  request("/me/saved-jobs/" + id, { method: saved ? "PUT" : "DELETE", headers: bearer(token) });

export type AuthMode = "register" | "login";
export const authenticate = (mode: AuthMode, email: string, password: string) =>
  json<{ token: string }>("/auth/" + mode, {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email, password }),
  });
