import type { CallToolResult } from "@modelcontextprotocol/sdk/types.js";
import { z } from "zod";
import { explanation, jobLine, jobPage, level, matches } from "./jobs.js";

const count = z.number().int().min(1).max(50).default(10);
export const searchInput = z.object({
  q: z.string().optional(), level: level.optional(), district: z.string().optional(),
  minSalaryMillionVnd: z.number().nonnegative().max(Number.MAX_SAFE_INTEGER / 1_000_000).optional(),
  lat: z.number().min(-90).max(90).optional(), lng: z.number().min(-180).max(180).optional(),
  radiusKm: z.number().nonnegative().optional(), page: z.number().int().nonnegative().default(0),
  size: count,
}).refine(({ lat, lng, radiusKm }) => {
  const supplied = [lat, lng, radiusKm].filter(value => value !== undefined).length;
  return supplied === 0 || supplied === 3;
}, "Supply lat, lng and radiusKm together, or omit all three.");

export const matchInput = z.object({
  limit: count, level: level.optional(), explainJobId: z.number().int().positive().optional(),
});

function failure(text: string): CallToolResult {
  return { isError: true, content: [{ type: "text", text }] };
}

function result(lines: string[], structuredContent: Record<string, unknown>): CallToolResult {
  return { content: [{ type: "text", text: lines.join("\n") }], structuredContent };
}

function apiUrl(path: string) {
  return new URL((process.env.JOBRADAR_API_URL || "http://localhost:8080").replace(/\/+$/, "") + path);
}

async function request(url: URL, init?: RequestInit): Promise<unknown> {
  const response = await fetch(url, init);
  if (!response.ok) throw response;
  return response.json();
}

function requestError(error: unknown, personal = false, explaining = false) {
  if (error instanceof Response) {
    if (personal && error.status === 401) return failure("Token expired or invalid. Log in again and update JOBRADAR_TOKEN.");
    if (personal && error.status === 404) return failure("Upload a CV in the web app at /cv." +
      (explaining ? " If you already have a CV, check the job id." : " No CV was found."));
    if (personal && error.status === 429) return failure("Too many requests or daily AI limit reached. Try again later.");
    if (personal && error.status === 503) return failure("AI features are not configured on the JobRadar server.");
    return failure(`JobRadar returned HTTP ${error.status}.`);
  }
  if (error instanceof z.ZodError || error instanceof SyntaxError) return failure("Unexpected JobRadar response format.");
  return failure("Could not reach JobRadar. Check JOBRADAR_API_URL and API availability.");
}

export async function searchJobs(input: unknown): Promise<CallToolResult> {
  const parsed = searchInput.safeParse(input);
  if (!parsed.success) return failure(z.prettifyError(parsed.error));
  const { minSalaryMillionVnd, ...filters } = parsed.data;
  try {
    const url = apiUrl("/api/jobs");
    for (const [key, value] of Object.entries(filters)) {
      if (value !== undefined) url.searchParams.set(key, String(value));
    }
    if (minSalaryMillionVnd !== undefined) {
      url.searchParams.set("minSalary", String(Math.round(minSalaryMillionVnd * 1_000_000)));
    }
    const { content: jobs, page } = jobPage.parse(await request(url));
    return result([`Total jobs: ${page.totalElements}`, ...jobs.map(jobLine)], { total: page.totalElements, jobs });
  } catch (error) {
    return requestError(error);
  }
}

export async function matchCv(input: unknown): Promise<CallToolResult> {
  const parsed = matchInput.safeParse(input);
  if (!parsed.success) return failure(z.prettifyError(parsed.error));
  const token = process.env.JOBRADAR_TOKEN?.trim();
  if (!token) return failure("Set JOBRADAR_TOKEN to the token from POST /api/auth/login or sign in via the web app.");
  const headers = { Authorization: `Bearer ${token}` };
  const { explainJobId, level, limit } = parsed.data;
  try {
    if (explainJobId !== undefined) {
      const url = apiUrl(`/api/me/matches/${explainJobId}/explain`);
      const feedback = explanation.parse(await request(url, { method: "POST", headers }));
      const jobUrl = apiUrl(`/api/jobs/${explainJobId}`).href;
      return result([
        `#${explainJobId} | ${feedback.score}% | ${jobUrl}`,
        `Matched skills: ${feedback.matchedSkills.join(", ") || "—"}`,
        `Missing skills: ${feedback.missingSkills.join(", ") || "—"}`,
        `CV suggestions: ${feedback.cvSuggestions.join(" • ") || "—"}`,
        `Summary: ${feedback.summary}`,
      ], { jobId: explainJobId, url: jobUrl, ...feedback });
    }
    const url = apiUrl("/api/me/matches");
    url.searchParams.set("limit", String(limit));
    if (level) url.searchParams.set("level", level);
    const ranked = matches.parse(await request(url, { headers }));
    return result([`Matches: ${ranked.length}`, ...ranked.map(({ job, score }) => `${score}% | ${jobLine(job)}`)], { matches: ranked });
  } catch (error) {
    return requestError(error, true, explainJobId !== undefined);
  }
}
