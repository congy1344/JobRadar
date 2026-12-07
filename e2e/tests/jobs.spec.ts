import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";

const intern = "Java Intern";

test("home lists the three jobs and filters by level", async ({ page }) => {
  await page.goto("/");
  const jobs = page.getByRole("article");
  await expect(jobs).toHaveCount(3);
  for (const name of [intern, "Frontend Fresher", "Junior QA Engineer"]) {
    await expect(jobs.getByRole("link", { name })).toBeVisible();
  }
  await page.getByRole("radio", { name: "Intern" }).check();
  await page.getByRole("button", { name: "Tìm việc", exact: true }).click();
  await expect(page).toHaveURL(url => url.searchParams.get("level") === "INTERN");
  await expect(jobs).toHaveCount(1);
  await expect(jobs.getByRole("link", { name: intern })).toBeVisible();
});

test("a job opens at its detail URL", async ({ page, request }) => {
  const api = process.env.API_URL || "http://localhost:8080";
  const response = await request.get(`${api}/api/jobs?level=INTERN`);
  await expect(response).toBeOK();
  const { content: [job] } = await response.json();
  await page.goto("/");
  await page.getByRole("link", { name: intern }).click();
  await expect(page).toHaveURL(`/jobs/${job.id}`);
  await expect(page.getByRole("heading", { level: 1, name: intern })).toBeVisible();
  await expect(page.getByText("Quận 1", { exact: true })).toBeVisible();
});

test("a new user can save and remove a job", async ({ page }) => {
  await page.goto("/register");
  await page.getByLabel("Email").fill(`reader-${randomUUID()}@example.test`);
  await page.getByLabel("Mật khẩu").fill("test-password");
  await page.getByRole("button", { name: "Đăng ký" }).click();
  await expect(page).toHaveURL("/saved");
  await page.getByRole("link", { name: "Tìm việc IT" }).click();
  const job = page.getByRole("link", { name: intern });
  await job.click();
  await page.getByRole("button", { name: "Lưu tin", exact: true }).click();
  const remove = page.getByRole("button", { name: "Bỏ lưu tin" });
  await expect(remove).toBeVisible();
  const saved = page.getByRole("navigation", { name: "Điều hướng chính" }).getByRole("link", { name: "Tin đã lưu" });
  await saved.click();
  await expect(page).toHaveURL("/saved");
  await job.click();
  await remove.click();
  await expect(page.getByRole("button", { name: "Lưu tin", exact: true })).toBeVisible();
  await saved.click();
  await expect(page.getByText("Bạn chưa lưu việc làm nào.", { exact: false })).toBeVisible();
});

test("home fits a 375px viewport", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 667 });
  await page.goto("/");
  await expect(page.getByRole("link", { name: intern })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(375);
});
