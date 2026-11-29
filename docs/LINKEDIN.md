Tìm việc IT đầu tiên, mình thường mở vài trang tuyển dụng cùng lúc. Một tin ghi “fresher”, tin khác yêu cầu một năm kinh nghiệm. Đọc xong phần kỹ năng, mình còn phải tra địa chỉ để biết có đi làm hằng ngày được không. Trong sáu tuần, mình xây JobRadar VN để gom những câu hỏi đó về một chỗ.

Mình dùng Java và Spring Boot để thu thập tin từ TopDev và CareerViet, PostgreSQL để lưu dữ liệu, Next.js và TypeScript cho giao diện. Phần crawler đơn giản đi nhiều khi mình thấy hai trang đều nhúng JSON-LD theo schema.org JobPosting. Mỗi nguồn có cách tìm đường dẫn riêng, còn phần đọc lương, địa chỉ và mô tả dùng chung một parser. Khi chọn nguồn, mình coi robots.txt là giới hạn cần kiểm tra. ITviec trả 403 qua Cloudflare cho bot nên mình bỏ nguồn này.

Phần mình thích nhất bắt đầu từ câu hỏi “CV của mình thiếu gì cho vị trí này?”. Voyage tạo embedding cho CV và mô tả công việc. pgvector giúp lấy các tin gần CV theo cosine distance. Khi mình chọn một tin để xem kỹ, Claude đọc hai văn bản và gợi ý phần cần bổ sung. Kết quả được lưu theo cặp CV và tin tuyển dụng, nên mở lại cùng tin không tốn thêm một lượt gọi Claude.

Mình cũng viết một MCP server để có thể nhờ Claude Code tìm việc bằng chính API của ứng dụng. Bài học đáng nhớ nhất lại đến từ một tin thi công điện nhẹ nằm ngay trên trang đã lọc: chọn đúng trang danh sách vẫn chưa đủ. Mình đưa tiêu đề đó vào unit test để lần sửa sau còn kiểm tra được.

GitHub: [điền link repo]  
Demo: [điền link sau khi triển khai]

#Java #SpringBoot #PostgreSQL #TimViecIT
