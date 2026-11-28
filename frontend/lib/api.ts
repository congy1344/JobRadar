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
  postedAt: string | null;
  crawledAt: string;
}

export interface JobPage {
  content: Job[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
}

export class ApiError extends Error {
  constructor(public status: number) { super(`HTTP ${status}`); }
}

export function errorText(error: unknown) {
  if (error instanceof ApiError && error.status === 400) return "Thông tin chưa hợp lệ. Vui lòng kiểm tra lại.";
  return "Chưa thể tải dữ liệu. Vui lòng kiểm tra kết nối và thử lại.";
}

async function request(path: string, init?: RequestInit): Promise<Response> {
  const server = typeof window === "undefined" ? process.env.API_URL : undefined;
  const base = server || process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  const response = await fetch(base.replace(/\/$/, "") + "/api" + path, {
    cache: "no-store", signal: AbortSignal.timeout(15000), ...init,
  });
  if (!response.ok) throw new ApiError(response.status);
  return response;
}

async function json<T>(path: string, init?: RequestInit): Promise<T> {
  return (await request(path, init)).json();
}

const bearer = (token: string) => ({ Authorization: "Bearer " + token });

export const searchJobs = (query: URLSearchParams) => json<JobPage>("/jobs?" + query);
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
