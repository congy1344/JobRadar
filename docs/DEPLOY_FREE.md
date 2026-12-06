# Hướng dẫn Deploy 100% Free (Vercel + Neon + Render + Gemini Free)

Kiến trúc miễn phí không cần thẻ ngân hàng:

- **PostgreSQL + pgvector**: [Neon](https://neon.tech) (Free tier 500 MB, hỗ trợ sẵn `pgvector`).
- **AI Embedding + Coaching**: [Google AI Studio](https://aistudio.google.com) (dùng 1 `GEMINI_API_KEY` miễn phí cho cả `gemini-embedding-001` 1024 chiều và `gemini-2.5-flash`).
- **Backend (Spring Boot Docker)**: [Render](https://render.com) (Free Web Service 512 MB RAM, HTTPS tự động).
- **Frontend (Next.js)**: [Vercel](https://vercel.com) (Hobby Free, CDN + HTTPS tự động).
- **Crawl định kỳ**: GitHub Actions workflow `.github/workflows/crawl.yml` gọi `POST /api/internal/crawl` mỗi 12 giờ (giúp đánh thức Render Free và tự dọn tin quá 30 ngày).

---

## Bước 1: Tạo Database trên Neon

1. Đăng nhập Neon (bằng GitHub hoặc Google) → tạo project `jobradar` (chọn region Singapore `ap-southeast-1` cho gần Việt Nam).
2. Vào **Connection Details**, lấy thông tin dạng `postgresql://<user>:<password>@<host>/<db>?sslmode=require`.
3. Chuyển sang JDBC URL cho Spring Boot:
   - `DB_URL`: `jdbc:postgresql://<host>/<db>?sslmode=require`
   - `DB_USER`: `<user>`
   - `DB_PASSWORD`: `<password>`
4. Không cần chạy SQL bằng tay: Flyway của backend sẽ tự bật `CREATE EXTENSION vector` và tạo toàn bộ bảng khi khởi động.

---

## Bước 2: Lấy `GEMINI_API_KEY` miễn phí

1. Truy cập [Google AI Studio](https://aistudio.google.com/apikey) bằng tài khoản Google của bạn.
2. Tạo API Key mới (không cần bật billing cho Free Tier).
3. Lưu lại key này để điền vào `GEMINI_API_KEY` ở Render.

---

## Bước 3: Push code lên GitHub & Deploy Backend lên Render

1. Commit toàn bộ code hiện tại và push lên GitHub repo của bạn.
2. Trên Render: chọn **New + → Blueprint** (hoặc **Web Service** trỏ tới repo), Render sẽ tự đọc file `render.yaml` ở thư mục gốc.
3. Điền các biến môi trường còn thiếu:
   - `DB_URL`, `DB_USER`, `DB_PASSWORD`: lấy từ Bước 1.
   - `GEMINI_API_KEY`: lấy từ Bước 2.
   - `CORS_ORIGIN`: tạm để `http://localhost:3000`, lát nữa có URL Vercel sẽ cập nhật lại thành `https://<ten-app>.vercel.app`.
   - `JWT_SECRET` và `CRAWL_TRIGGER_SECRET`: Render tự sinh sẵn (`generateValue: true`), nhớ copy lại giá trị `CRAWL_TRIGGER_SECRET` để dùng cho Bước 5.
4. Deploy xong, mở `https://<ten-backend>.onrender.com/actuator/health` thấy `{"status":"UP"}` là thành công.

---

## Bước 4: Deploy Frontend lên Vercel

1. Trên Vercel: chọn **Add New… → Project**, import cùng repo GitHub.
2. Trong phần **Root Directory**, chọn **`frontend`**.
3. Thêm biến môi trường:
   - `NEXT_PUBLIC_API_URL` = `https://<ten-backend>.onrender.com` (không có `/api` ở cuối).
   - `API_URL` = `https://<ten-backend>.onrender.com`
4. Nhấn **Deploy**.
5. Sau khi có domain Vercel (ví dụ `https://jobradar-vn.vercel.app`), quay lại **Render → Environment**, sửa `CORS_ORIGIN` thành đúng domain Vercel đó (có thể liệt kê nhiều domain cách nhau bằng dấu phẩy `,`) rồi lưu để Render tự khởi động lại.

---

## Bước 5: Kích hoạt Crawl tự động bằng GitHub Actions

1. Vào GitHub repo → **Settings → Secrets and variables → Actions → New repository secret**, thêm 2 secret:
   - `BACKEND_URL`: `https://<ten-backend>.onrender.com`
   - `CRAWL_TRIGGER_SECRET`: giá trị đã copy ở Bước 3.
2. Vào tab **Actions → Scheduled Crawl → Run workflow** để chạy đợt crawl đầu tiên lấy dữ liệu thật về Neon.
3. Mở web Vercel sau khoảng 2–3 phút để xem tin tuyển dụng và test tính năng upload CV PDF + giải thích AI bằng Gemini.

> **Lưu ý khi dùng gói Free**: Render Free sẽ ngủ sau 15 phút không có traffic, nên lượt truy cập đầu tiên sau khi ngủ có thể mất 30–45 giây để backend thức dậy.

---

## Bước 6: Chốt Portfolio

- Quay một GIF ngắn (20–30 giây) luồng *Tìm việc → Upload CV → Giải thích AI* và thay vào `<!-- TODO week 4: demo GIF here -->` trong `README.md`.
- Publish package `mcp-server/` lên npm (`cd mcp-server && npm publish`) nếu muốn người khác cài nhanh bằng `npx jobradar-mcp`.
- Cập nhật link GitHub & link live Vercel vào `docs/LINKEDIN.md`.
