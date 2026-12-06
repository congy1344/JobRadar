import assert from "node:assert/strict";
import { once } from "node:events";
import { createServer } from "node:http";
import { after, before, beforeEach, afterEach, test } from "node:test";
import { fileURLToPath } from "node:url";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { StdioClientTransport } from "@modelcontextprotocol/sdk/client/stdio.js";
import { matchCv, searchJobs } from "../dist/tools.js";
import { salary } from "../dist/jobs.js";

const job = {
  id: 7, title: "Java Intern", company: "Acme", level: "INTERN", url: "https://example.org/jobs/7",
  salaryMin: 10_000_000, salaryMax: 15_000_000, district: "Quận 1", skills: ["Java", "SQL"],
  postedAt: "2026-02-03T12:00:00Z",
};
const feedback = {
  score: 85, matchedSkills: ["Java"], missingSkills: ["SQL"], cvSuggestions: ["Describe a project"], summary: "Good fit",
};
const requests = [];
let status, base;
const stub = createServer((req, res) => {
  const url = new URL(req.url, base);
  requests.push({ url, method: req.method, auth: req.headers.authorization });
  const routes = {
    "GET /api/jobs": { content: [job], page: { number: 0, size: 10, totalElements: 19, totalPages: 2 } },
    "GET /api/me/matches": [{ job, score: 92 }],
    "POST /api/me/matches/7/explain": feedback,
  };
  const body = routes[`${req.method} ${url.pathname}`];
  res.writeHead(body ? status : 404, { "Content-Type": "application/json" });
  res.end(JSON.stringify(body ?? {}));
});
const prior = { JOBRADAR_API_URL: process.env.JOBRADAR_API_URL, JOBRADAR_TOKEN: process.env.JOBRADAR_TOKEN };
before(async () => {
  stub.listen(0, "127.0.0.1");
  await once(stub, "listening");
  base = `http://127.0.0.1:${stub.address().port}`;
});
beforeEach(() => {
  requests.length = 0;
  status = 200;
  process.env.JOBRADAR_API_URL = base + "/";
  process.env.JOBRADAR_TOKEN = "test-token";
});
afterEach(() => {
  for (const [key, value] of Object.entries(prior)) {
    if (value === undefined) delete process.env[key];
    else process.env[key] = value;
  }
});
after(() => new Promise(resolve => stub.close(resolve)));

test("formats VND ranges, fixed salaries, open bounds and negotiable salaries", () => {
  assert.equal(salary(10_000_000, 15_000_000), "10–15 triệu");
  assert.equal(salary(null, null), "Thỏa thuận");
  assert.equal(salary(10_500_000, null), "Từ 10,5 triệu");
  assert.equal(salary(null, 15_000_000), "Đến 15 triệu");
  assert.equal(salary(0, 0), "0 triệu");
});

test("encodes search filters in backend units and reads the total from page metadata", async () => {
  const filters = { q: "C++ & SQL", district: "Quận 1", level: "INTERN", lat: 0, lng: 106, radiusKm: 0, page: 1, size: 5 };
  const result = await searchJobs({ ...filters, minSalaryMillionVnd: 10.5 });
  assert.equal(result.structuredContent.total, 19);
  assert.deepEqual(Object.fromEntries(requests[0].url.searchParams),
    Object.fromEntries(Object.entries({ ...filters, minSalary: 10500000 }).map(([k, v]) => [k, String(v)])));
  assert.equal(requests[0].auth, undefined);
  for (const part of ["#7", job.title, job.company, job.level, "10–15 triệu", job.district, "Java, SQL", "2026-02-03", job.url]) {
    assert.ok(result.content[0].text.includes(part), part);
  }
});

test("rejects every partial radius combination and oversized pages before fetching", async () => {
  for (const input of [{ lat: 0 }, { lng: 0 }, { radiusKm: 1 }, { lat: 0, lng: 0 }, { lng: 0, radiusKm: 1 }, { lat: 0, radiusKm: 1 }]) {
    const result = await searchJobs(input);
    assert.equal(result.isError, true);
    assert.match(result.content[0].text, /lat, lng and radiusKm together/);
  }
  assert.equal((await searchJobs({ size: 51 })).isError, true);
  assert.equal((await matchCv({ limit: 51 })).isError, true);
  assert.equal(requests.length, 0);
});

test("explains how to sign in when the token is missing", async () => {
  delete process.env.JOBRADAR_TOKEN;
  const result = await matchCv({});
  assert.equal(result.isError, true);
  assert.match(result.content[0].text, /JOBRADAR_TOKEN.*POST \/api\/auth\/login.*web app/);
  assert.equal(requests.length, 0);
});

test("lists ranked matches and retrieves an explanation by id", async () => {
  const ranked = await matchCv({ level: "INTERN" });
  assert.equal(ranked.structuredContent.matches[0].score, 92);
  assert.match(ranked.content[0].text, /92%.*#7.*example.org/);
  assert.deepEqual(Object.fromEntries(requests[0].url.searchParams), { level: "INTERN", limit: "10" });
  const explained = await matchCv({ explainJobId: 7 });
  assert.deepEqual(explained.structuredContent, { jobId: 7, url: base + "/api/jobs/7", ...feedback });
  assert.equal(requests[1].method, "POST");
  assert.equal(requests[1].url.search, "");
  assert.ok(requests.every(r => r.auth === "Bearer test-token"));
});

test("maps private API errors to actionable messages", async () => {
  for (const [code, message] of [[401, /expired or invalid/], [404, /\/cv/], [429, /limit reached/], [503, /AI features are not configured/]]) {
    status = code;
    const result = await matchCv({});
    assert.equal(result.isError, true);
    assert.match(result.content[0].text, message);
  }
});

test("SDK client discovers both tools and searches over stdio", async () => {
  const client = new Client({ name: "jobradar-test", version: "1" });
  const transport = new StdioClientTransport({
    command: process.execPath, args: [fileURLToPath(new URL("../dist/index.js", import.meta.url))],
    env: { JOBRADAR_API_URL: base },
  });
  try {
    await client.connect(transport);
    const { tools } = await client.listTools();
    assert.deepEqual(tools.map(tool => tool.name).sort(), ["match_cv", "search_jobs"]);
    const result = await client.callTool({ name: "search_jobs", arguments: {} });
    assert.equal(result.structuredContent.total, 19);
    assert.match(result.content[0].text, /Total jobs: 19/);
    assert.deepEqual(Object.fromEntries(requests[0].url.searchParams), { page: "0", size: "10" });
  } finally {
    await client.close();
  }
});
