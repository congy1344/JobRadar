# Ôn phỏng vấn với JobRadar VN

## Java OOP

1. **Vì sao dùng record cho khoảng lương?** Hai cận tạo thành một giá trị. `Salary(Long min, Long max)` có accessor và phép so sánh theo giá trị, nên test so sánh được cả khoảng. Kiểu Long cho phép thiếu một cận. [Normalizer.java](../backend/src/main/java/vn/jobradar/crawler/Normalizer.java)
2. **Record có bất biến hoàn toàn không?** Record cố định các tham chiếu. Trong `Source`, component `listingUrls` mang kiểu List, nên tính bất biến của nội dung còn phụ thuộc cách tạo danh sách. [CrawlService.java](../backend/src/main/java/vn/jobradar/crawler/CrawlService.java)
3. **Vì sao Normalizer là final class?** Các quy tắc chuẩn hoá là hàm static dùng chung. Final chặn kế thừa, constructor private chặn việc tạo instance từ bên ngoài. [Normalizer.java](../backend/src/main/java/vn/jobradar/crawler/Normalizer.java)
4. **Encapsulation bảo vệ trạng thái nào?** `Busy` giấu tập user đang xử lý. Caller lấy một Slot bằng acquire rồi dùng try-with-resources để trả slot kể cả khi Claude báo lỗi. [MatchController.java](../backend/src/main/java/vn/jobradar/match/MatchController.java)
5. **Vì sao Job có setter?** Parser điền dữ liệu tin, geocoder bổ sung tọa độ sau. Entity giữ field private, chỉ có getter cho ID do DB cấp và setter cho các thuộc tính cần cập nhật. [Job.java](../backend/src/main/java/vn/jobradar/job/Job.java) [Geocoder.java](../backend/src/main/java/vn/jobradar/crawler/Geocoder.java)

## Spring

1. **Constructor injection giúp gì ở đây?** Constructor của CrawlService khai báo repository, geocoder, embeddings và cấu hình thời gian. Spring cung cấp các phụ thuộc này khi tạo service. [CrawlService.java](../backend/src/main/java/vn/jobradar/crawler/CrawlService.java)
2. **Crawler chạy lúc nào?** `@Scheduled` đọc cron cấu hình, mặc định mỗi sáu giờ theo múi giờ Việt Nam. crawlAll là synchronized để hai lần gọi trên cùng instance không chồng lên nhau. [CrawlService.java](../backend/src/main/java/vn/jobradar/crawler/CrawlService.java)
3. **Vì sao matches dùng @Transactional?** Endpoint đọc vector CV, lấy thứ hạng rồi nạp entity theo ID. Transaction read-only với REPEATABLE_READ giữ cùng snapshot cho các lượt đọc. SET LOCAL chỉ có hiệu lực trong transaction này. [MatchController.java](../backend/src/main/java/vn/jobradar/match/MatchController.java)
4. **Vì sao explain tránh transaction quanh Claude?** Cuộc gọi có thể mất hàng chục giây. Giữ connection hoặc row lock suốt lúc chờ sẽ chiếm tài nguyên DB. Sau khi nhận phản hồi, câu INSERT kiểm tra lại ID và uploaded_at của CV trước khi ghi cache. [MatchController.java](../backend/src/main/java/vn/jobradar/match/MatchController.java)
5. **Ai xác thực Bearer JWT?** Spring Security dùng JWT resource server với Nimbus decoder và khoá HS256. Filter chain mở quyền đọc tin và gọi API xác thực. Request cá nhân cần token hợp lệ, session là stateless. [SecurityConfig.java](../backend/src/main/java/vn/jobradar/auth/SecurityConfig.java)
6. **Ai chịu trách nhiệm thay đổi schema?** Backend có Flyway và module PostgreSQL để chạy migration theo phiên bản lúc khởi động. Hibernate dùng ddl-auto: validate để kiểm tra mapping. [pom.xml](../backend/pom.xml) [application.yml](../backend/src/main/resources/application.yml) [V4__cv_matching.sql](../backend/src/main/resources/db/migration/V4__cv_matching.sql)

## SQL và PostgreSQL

1. **V1 tạo index nào?** Index trên level phục vụ lọc, index trên posted_at DESC phục vụ lấy tin mới. Ràng buộc UNIQUE trên URL ngăn hai dòng cùng đường dẫn. [V1__init.sql](../backend/src/main/resources/db/migration/V1__init.sql)
2. **Bán kính tìm việc được tính thế nào?** Hàm distance_km dùng haversine để tính khoảng cách đường chim bay theo km. Controller so kết quả với bán kính. Hàm STRICT trả NULL khi tin thiếu tọa độ nên tin đó không qua điều kiện lọc. [V3__geocoding.sql](../backend/src/main/resources/db/migration/V3__geocoding.sql) [JobController.java](../backend/src/main/java/vn/jobradar/job/JobController.java)
3. **HNSW và toán tử `<=>` liên quan thế nào?** V4 tạo HNSW với vector_cosine_ops trên embedding 1.024 chiều. Endpoint sắp xếp khoảng cách cosine tăng dần để lấy top K. Điểm hiển thị là round((1 − distance) × 100). [V4__cv_matching.sql](../backend/src/main/resources/db/migration/V4__cv_matching.sql) [MatchController.java](../backend/src/main/java/vn/jobradar/match/MatchController.java)
4. **Upload CV lần hai có tạo dòng mới không?** UNIQUE trên cv.user_id kết hợp với ON CONFLICT (user_id) DO UPDATE để thay tên tệp, nội dung, vector và thời điểm upload. Sau đó ứng dụng xoá các lời giải thích cũ. [V4__cv_matching.sql](../backend/src/main/resources/db/migration/V4__cv_matching.sql) [MatchController.java](../backend/src/main/java/vn/jobradar/match/MatchController.java)
5. **Điều gì xảy ra khi ghi trùng một lời giải thích?** Khoá chính gồm cv_id và job_id. INSERT dùng ON CONFLICT DO NOTHING để giữ bản đã có. Khoá ngoại có cascade để xoá cache theo CV hoặc tin. [V4__cv_matching.sql](../backend/src/main/resources/db/migration/V4__cv_matching.sql) [MatchController.java](../backend/src/main/java/vn/jobradar/match/MatchController.java)

## JavaScript, TypeScript và Next.js

1. **Phần nào render ở server?** Trang chủ là async Server Component. Nó đọc searchParams, gọi API lấy một trang kết quả rồi render danh sách. [page.tsx](../frontend/app/page.tsx)
2. **Khi nào cần Client Component?** Trang matches dùng "use client" vì nó đọc trạng thái đăng nhập, dùng hook và phản hồi nút “Giải thích”. Người dùng có thể mở từng lời giải thích sau khi danh sách đã tải. [page.tsx](../frontend/app/matches/page.tsx)
3. **Bộ lọc có chia sẻ qua link được không?** Form dùng GET nên từ khoá, cấp bậc và quận nằm trong URL. Link phân trang sao chép query hiện tại rồi đổi page. Khi gửi form mới, bộ lọc bắt đầu lại ở trang đầu. [page.tsx](../frontend/app/page.tsx)
4. **Hai phía thống nhất đơn vị lương thế nào?** UI nhận triệu đồng. Trang chủ đổi salaryMillions thành minSalary bằng phép nhân một triệu và làm tròn trước khi gửi API. [page.tsx](../frontend/app/page.tsx)
5. **Tại sao có hai URL backend?** Phía server ưu tiên API_URL để gọi backend trong mạng Compose. Browser dùng NEXT_PUBLIC_API_URL. Cả hai đều thêm tiền tố /api. [api.ts](../frontend/lib/api.ts)
6. **Vị trí được đưa vào bộ lọc ra sao?** Sau khi được cấp quyền, NearMe đọc tọa độ từ browser, giữ các field của form, thêm lat, lng và radiusKm rồi chuyển URL bằng router. Chia sẻ URL đó cũng chia sẻ tọa độ. [NearMe.tsx](../frontend/components/NearMe.tsx)
7. **TypeScript giới hạn cấp bậc thế nào?** Mảng levels dùng `as const`. Kiểu `(typeof levels)[number]` tạo union từ chính ba giá trị trong mảng. Trường level của Job còn chấp nhận null. [api.ts](../frontend/lib/api.ts)

## Testing và CI

1. **Test nào bắt lại lỗi ngoài ngành của TopDev?** Unit test đưa tiêu đề thi công ELV cùng tag “IT Infrastructure” vào classifier. Ca đối chứng giữ tin có kỹ năng SQL và các tiêu đề IT tiếng Việt. [NormalizerTest.java](../backend/src/test/java/vn/jobradar/crawler/NormalizerTest.java)
2. **Kiểm thử parser có cần gọi trang tuyển dụng thật?** Test nạp HTML fixture bằng Jsoup rồi kiểm tra công ty, kỹ năng, lương và địa chỉ. Cùng một bản HTML giúp tái hiện lỗi khi nguồn ngoài thay đổi. [JobPostingParserTest.java](../backend/src/test/java/vn/jobradar/crawler/JobPostingParserTest.java)
3. **Tại sao cần Testcontainers?** Integration test chạy Spring và PostgreSQL có pgvector thật để kiểm tra truy vấn vector trên đúng loại DB. Annotation cho phép bỏ qua nhóm test này khi thiếu Docker. [MatchControllerTest.java](../backend/src/test/java/vn/jobradar/match/MatchControllerTest.java)
4. **Test matching có tốn tiền gọi API không?** HTTP server cục bộ giả lập Voyage với vector biết trước. CvCoach là mock, còn request đi qua MockMvc và DB thật. [MatchControllerTest.java](../backend/src/test/java/vn/jobradar/match/MatchControllerTest.java)
5. **Playwright kiểm tra hành vi nào?** Chromium lọc danh sách, mở trang chi tiết, đăng ký rồi lưu và bỏ lưu tin. Một test riêng kiểm tra chiều rộng trang ở viewport 375 px. [jobs.spec.ts](../e2e/tests/jobs.spec.ts)
6. **CI chạy theo thứ tự nào?** Backend test, frontend lint/build và MCP test là các job riêng. E2E chờ backend và frontend thành công, dựng Compose rồi chạy Chromium. Khi lỗi, CI tải lên báo cáo Playwright và luôn dọn stack test. [ci.yml](../.github/workflows/ci.yml)

## Giải thích kiến trúc project trong 2 phút

**Kịch bản nói**

“Em làm JobRadar VN cho người mới tìm việc IT. Ví dụ, một bạn muốn tìm thực tập Java quanh nhà rồi xem CV của mình có đáp ứng mô tả công việc hay không. Hai thao tác ấy dùng hai luồng khác nhau.

Đầu tiên, Spring Boot chạy crawler theo lịch. Mỗi nguồn có cách tìm link riêng, còn trang chi tiết được đọc bằng một parser chung cho JSON-LD JobPosting. Backend xác định cấp bậc, kiểm tra dấu hiệu IT và chuẩn hoá lương. Với một tin được giữ lại, backend tra địa chỉ qua cache rồi lưu vào PostgreSQL. Nhờ vậy lúc bạn bật tìm gần nhà, API chỉ cần lọc trên tọa độ đã có. Giao diện Next.js giữ bộ lọc trong URL, nên bạn có thể quay lại đúng danh sách đang xem.

Nếu bạn tải CV PDF, backend trích văn bản và nhờ Voyage tạo vector. PostgreSQL dùng pgvector để tìm mô tả công việc gần CV. Điểm tương đồng giúp chọn tin để đọc kỹ. Khi bạn bấm giải thích, Claude mới đọc CV và mô tả để gợi ý kỹ năng cần bổ sung. Kết quả được lưu theo cặp CV và tin. Một quyết định em có thể giải thích sâu hơn là cách kiểm tra phiên bản CV trước khi lưu kết quả từ một API chậm.

Ngoài giao diện web, em viết MCP server chạy qua stdio. Claude Code gọi cùng REST API để tìm tin hoặc xem kết quả matching, nên logic tìm kiếm và phân quyền chỉ nằm ở backend.” [JobPostingParser.java](../backend/src/main/java/vn/jobradar/crawler/JobPostingParser.java) [Geocoder.java](../backend/src/main/java/vn/jobradar/crawler/Geocoder.java) [page.tsx](../frontend/app/page.tsx) [MatchController.java](../backend/src/main/java/vn/jobradar/match/MatchController.java) [index.ts](../mcp-server/src/index.ts)

**Câu hỏi nối tiếp**

1. **Muốn thêm nguồn tuyển dụng thì sửa đâu?** Nếu nguồn cũng cung cấp cấu trúc JobPosting đang hỗ trợ, bổ sung cấu hình nguồn và quy tắc tìm link, rồi dùng fixture xác minh parser. [CrawlService.java](../backend/src/main/java/vn/jobradar/crawler/CrawlService.java) [JobPostingParser.java](../backend/src/main/java/vn/jobradar/crawler/JobPostingParser.java) [JobPostingParserTest.java](../backend/src/test/java/vn/jobradar/crawler/JobPostingParserTest.java)
2. **Khi geocoder lỗi thì mất tin không?** Crawler ghi log và tiếp tục lưu tin. Tin thiếu tọa độ vẫn xuất hiện trong tìm kiếm thông thường. [CrawlService.java](../backend/src/main/java/vn/jobradar/crawler/CrawlService.java) [JobController.java](../backend/src/main/java/vn/jobradar/job/JobController.java)
3. **Khi nào hệ thống coi hai tin là trùng?** Crawler kiểm tra URL trước khi tải chi tiết và DB có UNIQUE trên URL. Hai nguồn đăng cùng vị trí với URL khác vẫn có thể tạo hai dòng. [CrawlService.java](../backend/src/main/java/vn/jobradar/crawler/CrawlService.java) [V1__init.sql](../backend/src/main/resources/db/migration/V1__init.sql)
4. **Điểm matching giúp quyết định gì?** Nó xếp thứ tự tin có embedding theo mức tương đồng với CV. Người tìm việc có thể mở JD hoặc yêu cầu giải thích để tự đánh giá từng yêu cầu. [MatchController.java](../backend/src/main/java/vn/jobradar/match/MatchController.java) [page.tsx](../frontend/app/matches/page.tsx)
5. **Claude Code kết nối bằng cách nào?** MCP server đăng ký hai tool qua stdio. Tool tìm kiếm dùng API công khai, còn tool cá nhân cần JWT và CV đã tải lên. [index.ts](../mcp-server/src/index.ts)
