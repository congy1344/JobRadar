import { z } from "zod";

export const level = z.enum(["INTERN", "FRESHER", "JUNIOR"]);
const job = z.object({
  id: z.number(), title: z.string(), company: z.string().nullable(),
  url: z.string(), level: level.nullable(), district: z.string().nullable(),
  salaryMin: z.number().nullable(), salaryMax: z.number().nullable(),
  skills: z.array(z.string()).nullable(), postedAt: z.string().nullable(),
});

const millions = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 3 });
export function salary(min: number | null, max: number | null) {
  const format = (vnd: number) => millions.format(vnd / 1_000_000);
  if (min === null) return max === null ? "Thỏa thuận" : `Đến ${format(max)} triệu`;
  if (max === null) return `Từ ${format(min)} triệu`;
  return min === max ? `${format(min)} triệu` : `${format(min)}–${format(max)} triệu`;
}

const listing = job.transform(({ salaryMin, salaryMax, ...rest }) => ({
  ...rest, salary: salary(salaryMin, salaryMax),
}));

export const jobPage = z.object({
  content: z.array(listing),
  page: z.object({ totalElements: z.number() }),
});
export const matches = z.array(z.object({ job: listing, score: z.number() }));
export const explanation = z.object({
  matchedSkills: z.array(z.string()), missingSkills: z.array(z.string()),
  cvSuggestions: z.array(z.string()), summary: z.string(), score: z.number(),
});

export function jobLine(job: z.output<typeof listing>) {
  return [
    `#${job.id} ${job.title}`, job.company ?? "—", job.level ?? "—", job.salary,
    job.district ?? "—", `Skills: ${job.skills?.join(", ") || "—"}`,
    `Posted: ${job.postedAt?.slice(0, 10) ?? "—"}`, job.url,
  ].join(" | ");
}
