# Lộ trình 6 tuần

Mỗi tuần ~30–40 giờ. Đích: project deploy thật + package npm + CV mới trước mùa tuyển sau Tết.

## Tuần 1 – Backend Spring Boot 3 + PostgreSQL
- [x] Khởi tạo `backend/` (Spring Boot 3, Java 21, Flyway, PostgreSQL)
- [x] Schema: bảng `job` (nguồn lưu ở cột `source`; thêm bảng khi thật sự cần)
- [x] Crawler Jsoup: TopDev + CareerViet (đọc JSON-LD `JobPosting`). ITviec bị loại vì Cloudflare trả 403 cho bot
- [x] Chạy theo lịch (`@Scheduled`, 6 giờ/lần), nghỉ 3s trước mỗi request, bỏ qua URL đã có trong DB
- [ ] Chạy thử crawl thật vào Postgres (cần bật Docker)
- [x] Chuẩn hoá dữ liệu: lương (min/max VND), cấp bậc (intern/fresher/junior), quận — `crawler/Normalizer`
- [ ] Khử trùng lặp tin (hiện dùng `url` unique; thêm hash title + company nếu một tin xuất hiện ở nhiều nguồn)
- [x] REST API: `GET /api/jobs` có filter + phân trang

## Tuần 2 – Frontend Next.js + TypeScript
- [x] Khởi tạo `frontend/` (Next.js App Router, TypeScript)
- [x] Trang danh sách + chi tiết tin
- [x] Bộ lọc: từ khóa (vị trí, công ty), cấp bậc, quận và lương
- [x] Backend: geocode địa chỉ bằng OpenStreetMap (Nominatim, cache kết quả, tôn trọng 1 req/s), lọc theo khoảng cách
- [x] Backend: đăng ký, đăng nhập + lưu tin
- [x] Frontend: giao diện đăng nhập, lưu tin và lọc theo khoảng cách

## Tuần 3 – AI
- [x] Upload CV PDF, trích text
- [x] Bật pgvector, tạo embedding cho JD và CV
- [x] Chấm điểm khớp CV–JD (cosine similarity)
- [x] LLM giải thích: thiếu kỹ năng gì, gợi ý sửa CV
- [x] Hiển thị điểm khớp + giải thích trên UI

## Tuần 4 – Chất lượng & deploy
- [x] JUnit 5 + Testcontainers (Postgres thật)
- [x] Playwright e2e cho luồng chính
- [x] Docker Compose cho toàn bộ stack
- [x] GitHub Actions CI (build + test)
- [ ] Deploy (cần tài khoản của bạn) — đã có [hướng dẫn VPS](docs/DEPLOY.md)
- [x] README tiếng Anh
- [ ] GIF demo (cần tài khoản của bạn)

## Tuần 5 – MCP server (TypeScript)
- [x] Khởi tạo `mcp-server/` với `@modelcontextprotocol/sdk`
- [x] Tool `search_jobs` (từ khóa, level, salary, location, radius)
- [x] Tool `match_cv` (CV đã tải lên → top jobs + giải thích)
- [x] Test kết nối stdio với Claude Code
- [ ] Publish lên npm (cần tài khoản của bạn)

## Tuần 6 – Hoàn thiện
- [ ] Sửa CV, thêm JobRadar vào CV (cần CV thật của bạn)
- [x] Viết bài LinkedIn kể quá trình làm — [bản nháp đã có](docs/LINKEDIN.md)
- [x] Chuẩn bị câu hỏi và kịch bản luyện phỏng vấn — [tài liệu đã có](docs/INTERVIEW.md)
