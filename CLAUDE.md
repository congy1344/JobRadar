# JobRadar VN

App gom tin tuyển dụng IT intern/fresher VN, lọc theo khoảng cách, so khớp CV–JD bằng AI, kèm MCP server.

- Kế hoạch & tiến độ: [ROADMAP.md](ROADMAP.md) — tick checklist khi xong việc.
- Kiến trúc & data model: [ARCHITECTURE.md](ARCHITECTURE.md) — cập nhật khi đổi schema hoặc quyết định lớn.

## Cấu trúc
- `backend/` — Java 21, Spring Boot 3, PostgreSQL + pgvector, Jsoup, Flyway
- `frontend/` — Next.js, TypeScript
- `mcp-server/` — TypeScript, `@modelcontextprotocol/sdk`, publish npm

## Quy ước
- Code, commit, README: tiếng Anh. Tài liệu nội bộ có thể tiếng Việt.
- Schema chỉ đổi qua migration Flyway.
- Crawler phải có rate limit; không crawl dồn dập nguồn nào.
- Secrets chỉ nằm trong `.env` (không commit), mẫu ở `.env.example`.
- Test DB dùng Testcontainers, không mock repository.
