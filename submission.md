# PHIẾU NỘP BÀI – HACKATHON 01 (150 PHÚT)

- **Mã đề:** 01
- **Họ và tên:** (Điền họ tên sinh viên trước khi nộp)
- **Lớp:** (Điền lớp trước khi nộp)
- **Link repository GitHub:** https://github.com/QuangVinh1605/CNTT1_AIDD_OnTap.git
- **Hệ điều hành:** Linux (Ubuntu, kernel 7.0.0-48-generic)
- **Phiên bản Java, Gradle, Node:** Java 17.0.19 (Temurin), Gradle 8.14.3 / 9.2.0, Node v24.18.0 (npm 11.16.0)

---

## 1. Tóm tắt quy trình AI-Driven & Tài liệu trong repository
Liệt kê đường dẫn các tệp quy ước, phân tích/đặc tả và kế hoạch bạn đã tạo trong repository:

```text
- .agents/AGENTS.md: Quy ước dự án, rào chắn an toàn (.env, sample-agent.diff, PAWCARE_TODAY=2026-12-20, không hard-delete), quy tắc kỹ thuật (Strict Date uuuu-MM-dd, GlobalExceptionHandler { "error": "..." }, tách sức chứa theo checkInDate + kennelType, công thức daysBefore từ today, @Transactional).
- docs/SPEC.md: Đặc tả chi tiết DB schema (mở rộng bảng stays + bảng reschedule_logs), hợp đồng REST API cho Vấn đề 1–3, ma trận edge cases (200/201/400/404/409) và phạm vi ngoài bài toán.
- docs/PLAN.md: Kế hoạch thực thi theo từng bước (Step 0 -> Step 6), bộ lệnh curl kiểm chứng thật trên MySQL 8 và hướng dẫn phân tích Vấn đề 4.

Quy trình AI-Driven đã áp dụng:
1. Đọc quy ước (.agents/AGENTS.md), đặc tả (docs/SPEC.md) và kế hoạch (docs/PLAN.md), commit tài liệu nền trước khi viết code.
2. Triển khai từng bước theo TDD (viết test fail RED -> cài đặt tối thiểu GREEN -> chạy gradle test + bootRun + curl kiểm chứng trên MySQL 8) và tách commit sạch theo từng vấn đề.
3. Ghép nối React frontend (App.jsx, styles.css), chạy npm run build và kiểm tra trực tiếp luồng thao tác + reload persistence trên trình duyệt.
4. Review độc lập toàn nhánh sau hoàn thiện, bổ sung pessimistic lock (findByIdForUpdate) và mở rộng test (39/39 test pass).
```

---

## 2. Bằng chứng chạy thật – Vấn đề 1 (Quản lý đơn cốt lõi: Danh sách, Lọc, Tạo đơn, Huỷ đơn)
Dán đầu vào và kết quả chạy thực tế (cả ca thành công lẫn ca lỗi biên như tìm `" milo "`, trạng thái sai, đầy 4 chuồng, huỷ đơn đã huỷ):

> Ghi chú môi trường chạy kiểm chứng: trên máy hiện tại cổng `8080` và `3306` đang được dùng bởi container khác (`affiliate-backend`, `campus-hub-mysql`), nên backend chạy kiểm chứng qua `gradle bootRun --args='--server.port=18080'` kết nối MySQL 8 (`mysql:8.0`) tại cổng `3309` với `PAWCARE_TODAY=2026-12-20` và dữ liệu gốc từ `pawcare-clinic/database/init.sql`.

```text
$ curl -s http://localhost:18080/api/health
{"today":"2026-12-20","ok":true}

# 1. Tìm " milo " (có khoảng trắng, không phân biệt hoa thường)
$ curl -s -i "http://localhost:18080/api/stays?petName=%20milo%20"
HTTP/1.1 200
[{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-25","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"loyaltyCode":null,"discount":0,"finalAmount":null}]

# 2. Lọc trạng thái sai -> 400
$ curl -s -i "http://localhost:18080/api/stays?status=UNKNOWN"
HTTP/1.1 400
{"error":"Invalid status: UNKNOWN"}

# 3. Tạo đơn hợp lệ -> 201
$ curl -s -i -X POST http://localhost:18080/api/stays -H "Content-Type: application/json" \
  -d '{"petName":"Tom","ownerName":"Nguyen An","kennelType":"SMALL","checkInDate":"2026-12-24","nights":2}'
HTTP/1.1 201
{"id":10,"petName":"Tom","ownerName":"Nguyen An","kennelType":"SMALL","checkInDate":"2026-12-24","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"loyaltyCode":null,"discount":0,"finalAmount":null}

# 4. Ngày lịch không hợp lệ (2026-02-31) -> 400
$ curl -s -i -X POST http://localhost:18080/api/stays -H "Content-Type: application/json" \
  -d '{"petName":"Tom","ownerName":"Nguyen An","kennelType":"SMALL","checkInDate":"2026-02-31","nights":2}'
HTTP/1.1 400
{"error":"checkInDate must be a valid YYYY-MM-DD date"}

# 5. Đầy 4 chuồng SMALL ngày 2026-12-26 -> 409
$ curl -s -i -X POST http://localhost:18080/api/stays -H "Content-Type: application/json" \
  -d '{"petName":"Chip","ownerName":"Le Binh","kennelType":"SMALL","checkInDate":"2026-12-26","nights":1}'
HTTP/1.1 409
{"error":"Daily capacity full for SMALL on 2026-12-26"}

# 6. Huỷ đơn đã CANCELLED (#4) -> 409
$ curl -s -i -X POST http://localhost:18080/api/stays/4/cancel
HTTP/1.1 409
{"error":"Only BOOKED stays can be cancelled"}

# 7. Huỷ đơn không tồn tại (#999) -> 404
$ curl -s -i -X POST http://localhost:18080/api/stays/999/cancel
HTTP/1.1 404
{"error":"Stay not found: 999"}

# 8. Huỷ đơn BOOKED (#10) -> 200 (chuyển status thành CANCELLED, không xoá dòng)
$ curl -s -i -X POST http://localhost:18080/api/stays/10/cancel
HTTP/1.1 200
{"id":10,"petName":"Tom","ownerName":"Nguyen An","kennelType":"SMALL","checkInDate":"2026-12-24","nights":2,"totalPrice":400000,"status":"CANCELLED","rescheduleCount":0,"totalFee":0,"loyaltyCode":null,"discount":0,"finalAmount":null}
```

---

## 3. Bằng chứng chạy thật – Vấn đề 2 (Đổi ngày nhận chuồng & Lịch sử đổi lịch)
Dán đầu vào và kết quả chạy thực tế (phí 0%, phí 15%, phí 30%, chặn lần 3, chặn đầy 4 chỗ cùng loại, lịch sử đổi):

```text
# (Reset DB về 9 bản ghi gốc từ init.sql trước khi chạy Vấn đề 2)

# 1. Phí 0% (#1 Milo: 2026-12-25 -> 2026-12-27, báo trước 5 ngày từ TODAY=2026-12-20)
$ curl -s -i -X POST http://localhost:18080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-27"}'
HTTP/1.1 200
{"stay":{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-27","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":1,"totalFee":0,"loyaltyCode":null,"discount":0,"finalAmount":null},"fee":0,"history":[{"id":1,"stayId":1,"oldDate":"2026-12-25","newDate":"2026-12-27","daysBefore":5,"fee":0,"rescheduledOn":"2026-12-20"}]}

# 2. Phí 15% (#2 Bong: 2026-12-22 -> 2026-12-29, báo trước 2 ngày => 15% * 600000 = 90000)
$ curl -s -i -X POST http://localhost:18080/api/stays/2/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
HTTP/1.1 200
{"stay":{"id":2,"petName":"Bong","ownerName":"Tran Quoc Bao","kennelType":"SMALL","checkInDate":"2026-12-29","nights":3,"totalPrice":600000,"status":"BOOKED","rescheduleCount":1,"totalFee":90000,"loyaltyCode":null,"discount":0,"finalAmount":null},"fee":90000,"history":[{"id":2,"stayId":2,"oldDate":"2026-12-22","newDate":"2026-12-29","daysBefore":2,"fee":90000,"rescheduledOn":"2026-12-20"}]}

# 3. Phí 30% + Tách sức chứa LARGE/SMALL (#3 Lucky LARGE: 2026-12-20 -> 2026-12-26 => 30% * 500000 = 150000, vẫn thành công dù SMALL đã đầy 4/4)
$ curl -s -i -X POST http://localhost:18080/api/stays/3/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-26"}'
HTTP/1.1 200
{"stay":{"id":3,"petName":"Lucky","ownerName":"Le Thu Ha","kennelType":"LARGE","checkInDate":"2026-12-26","nights":2,"totalPrice":500000,"status":"BOOKED","rescheduleCount":1,"totalFee":150000,"loyaltyCode":null,"discount":0,"finalAmount":null},"fee":150000,"history":[{"id":3,"stayId":3,"oldDate":"2026-12-20","newDate":"2026-12-26","daysBefore":0,"fee":150000,"rescheduledOn":"2026-12-20"}]}

# 4. Chặn đầy 4 chỗ cùng loại SMALL (#1 -> 2026-12-26) -> 409
$ curl -s -i -X POST http://localhost:18080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-26"}'
HTTP/1.1 409
{"error":"Daily capacity full for SMALL on 2026-12-26"}

# 5. Đổi lần 2 trên #1 thành công, chặn lần 3 -> 409
$ curl -s -i -X POST http://localhost:18080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-28"}'
HTTP/1.1 200
{"stay":{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-28","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":2,"totalFee":0,"loyaltyCode":null,"discount":0,"finalAmount":null},"fee":0,"history":[{"id":1,"stayId":1,"oldDate":"2026-12-25","newDate":"2026-12-27","daysBefore":5,"fee":0,"rescheduledOn":"2026-12-20"},{"id":4,"stayId":1,"oldDate":"2026-12-27","newDate":"2026-12-28","daysBefore":7,"fee":0,"rescheduledOn":"2026-12-20"}]}

$ curl -s -i -X POST http://localhost:18080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-30"}'
HTTP/1.1 409
{"error":"Maximum reschedule limit reached"}

# 6. Lấy lịch sử đổi ngày đã lưu trong MySQL (GET /api/stays/1/reschedules)
$ curl -s -i http://localhost:18080/api/stays/1/reschedules
HTTP/1.1 200
{"stayId":1,"history":[{"id":1,"stayId":1,"oldDate":"2026-12-25","newDate":"2026-12-27","daysBefore":5,"fee":0,"rescheduledOn":"2026-12-20"},{"id":4,"stayId":1,"oldDate":"2026-12-27","newDate":"2026-12-28","daysBefore":7,"fee":0,"rescheduledOn":"2026-12-20"}]}
```

---

## 4. Bằng chứng chạy thật – Vấn đề 3 (Hoàn tất đơn với PAW10 & Báo cáo theo ngày)
Dán đầu vào và kết quả chạy thực tế (hoàn tất đơn #2 có PAW10, từ chối mã sai/đơn 1 đêm, báo cáo ngày 2026-12-29 & 2026-12-26):

```text
# 1. Hoàn tất đơn #2 (600,000 + 90,000 fee) với mã PAW10 -> discount=60000, finalAmount=630000
$ curl -s -i -X POST http://localhost:18080/api/stays/2/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"PAW10"}'
HTTP/1.1 200
{"id":2,"petName":"Bong","ownerName":"Tran Quoc Bao","kennelType":"SMALL","checkInDate":"2026-12-29","nights":3,"totalPrice":600000,"status":"COMPLETED","rescheduleCount":1,"totalFee":90000,"loyaltyCode":"PAW10","discount":60000,"finalAmount":630000}

# 2. Từ chối mã giảm giá sai -> 400
$ curl -s -i -X POST http://localhost:18080/api/stays/6/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"BADCODE"}'
HTTP/1.1 400
{"error":"Invalid loyalty code: BADCODE"}

# 3. Từ chối PAW10 trên đơn 1 đêm (#6) -> 400
$ curl -s -i -X POST http://localhost:18080/api/stays/6/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"PAW10"}'
HTTP/1.1 400
{"error":"Loyalty code PAW10 requires at least 2 nights"}

# 4. Chặn huỷ và đổi lịch sau khi đã COMPLETED (#2) -> 409
$ curl -s -i -X POST http://localhost:18080/api/stays/2/cancel
HTTP/1.1 409
{"error":"Only BOOKED stays can be cancelled"}

$ curl -s -i -X POST http://localhost:18080/api/stays/2/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-30"}'
HTTP/1.1 409
{"error":"Only BOOKED stays can be rescheduled"}

# 5. Báo cáo ngày 2026-12-29 và 2026-12-26
$ curl -s -i "http://localhost:18080/api/reports/daily?date=2026-12-29"
HTTP/1.1 200
{"date":"2026-12-29","capacity":{"SMALL":{"used":0,"available":4,"max":4},"LARGE":{"used":0,"available":4,"max":4}},"revenue":{"completedCount":1,"baseRevenue":600000,"totalRescheduleFee":90000,"totalDiscount":60000,"netRevenue":630000}}

$ curl -s -i "http://localhost:18080/api/reports/daily?date=2026-12-26"
HTTP/1.1 200
{"date":"2026-12-26","capacity":{"SMALL":{"used":4,"available":0,"max":4},"LARGE":{"used":1,"available":3,"max":4}},"revenue":{"completedCount":0,"baseRevenue":0,"totalRescheduleFee":0,"totalDiscount":0,"netRevenue":0}}

# 6. Thiếu date hoặc ngày không hợp lệ -> 400
$ curl -s -i "http://localhost:18080/api/reports/daily"
HTTP/1.1 400
{"error":"date is required (YYYY-MM-DD)"}

$ curl -s -i "http://localhost:18080/api/reports/daily?date=2026-02-31"
HTTP/1.1 400
{"error":"date must be a valid YYYY-MM-DD date"}
```

---

## 5. Phản biện mã agent – Vấn đề 4 (`sample-agent.diff`)

| STT | Vị trí / Đoạn mã lỗi | Hậu quả khi chạy thực tế | Cách sửa đúng |
|---|---|---|---|
| 1 | `cancelStay(Long stayId)` (dòng `-89` đến `-91` trong `sample-agent.diff`, xoá điều kiện `if (stay.getStatus() != StayStatus.BOOKED) { throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled"); }`) | Gây lỗi hồi quy do sửa lan ngoài phạm vi: đơn đã `CANCELLED` (`#4`) hoặc đã `COMPLETED` và chốt doanh thu (`#5`) vẫn bị huỷ lại và ghi đè thành `CANCELLED` thay vì trả về `409 Conflict`, làm sai báo cáo doanh thu và vi phạm khoá trạng thái. | Khôi phục kiểm tra `if (stay.getStatus() != StayStatus.BOOKED)` ném `ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled")` và không chạm vào `cancelStay` khi làm tính năng đổi lịch. |
| 2 | `rescheduleStay(...)` — dòng `27` trong `sample-agent.diff`: `long usedCapacity = stayRepository.countByCheckInDateAndStatus(newDate, StayStatus.BOOKED);` | Đếm gộp cả hai loại chuồng `SMALL` và `LARGE` thay vì tách riêng từng loại. Khi ngày `2026-12-26` có 4 đơn `SMALL` (`#6`–`#9`) và 0 đơn `LARGE`, đổi đơn `LARGE` (`#3 Lucky`) sang ngày này bị từ chối nhầm bằng lỗi `409`, đồng thời sai giới hạn sức chứa thực tế của từng loại chuồng. | Đổi sang truy vấn theo cả ngày, loại chuồng của đơn và trạng thái: `stayRepository.countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), StayStatus.BOOKED)`. |
| 3 | `rescheduleStay(...)` — dòng `32` (`ChronoUnit.DAYS.between(stay.getCheckInDate(), newDate)`) và dòng `41` (`return new RescheduleResponse(stay, fee, List.of());`), đồng thời thiếu kiểm tra `newDate < TODAY`, trùng ngày cũ và đơn quá hạn | Tính sai phí đổi lịch vì lấy khoảng cách giữa *ngày cũ* và *ngày mới* thay vì từ `today` tới *ngày nhận cũ* (ví dụ đổi `#3` từ `2026-12-20` sang `2026-12-26` ra `6` ngày -> miễn phí `0` thay vì `30%` = `150,000`; dời sớm hơn ngày cũ ra số âm -> miễn phí sai). Ngoài ra còn cho đổi sang ngày quá khứ/trùng ngày cũ hoặc đơn đã quá hạn, và không lưu `reschedule_logs` nên reload trang sẽ mất lịch sử. | 1) Kiểm tra `newDate` hợp lệ (`!newDate.isBefore(today)` và `!newDate.equals(stay.getCheckInDate())`, sai trả `400`). 2) Tính `long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate())`, nếu `daysBefore < 0` trả `409`. 3) Lưu `RescheduleLog` qua `rescheduleLogRepository.save(...)` trong `@Transactional` và trả lịch sử thực từ DB thay cho `List.of()`. |

---

## 6. Rà soát thay đổi, Build React & Lịch sử Git
Dán kết quả `git log --oneline`, `git diff --stat` (hoặc `git log --stat -n 3`), `git status` và kết quả `npm run build` ở `frontend/`:

```text
$ cd pawcare-clinic/frontend && npm run build
> pawcare-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming (1) index.htmltransforming (21) node_modules/react-dom/index.js✓ 31 modules transformed.
rendering chunks (1)...computing gzip size (0)...computing gzip size (1)...computing gzip size (2)...computing gzip size (3)...dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DA4_eizq.css    1.69 kB │ gzip:  0.71 kB
dist/assets/index-BKRFEoPA.js   151.74 kB │ gzip: 48.56 kB
✓ built in 384ms

$ git log --oneline -n 7
4897209 (HEAD -> main) fix(backend): add pessimistic write lock and expand test coverage
0bcf660 feat(frontend): integrate stays, reschedule history, completion, and daily report UI
d082e0b feat(backend): add stay completion with PAW10 and daily report (Problem 3)
0c2056c feat(backend): add reschedule fee calculation and history persistence (Problem 2)
93790f3 feat(backend): implement core stay management APIs (Problem 1)
87204a1 docs: add project rules, specification, and execution plan
dd3c49f (origin/main) first commit

$ git diff --stat dd3c49f..HEAD
 .agents/AGENTS.md                                  |  24 ++
 docs/PLAN.md                                       | 102 ++++++
 docs/SPEC.md                                       | 177 +++++++++
 .../com/pawcare/controller/ReportController.java   |  23 ++
 .../com/pawcare/controller/StayController.java     |  63 ++++
 .../java/com/pawcare/dto/CompleteStayRequest.java  |  13 +
 .../java/com/pawcare/dto/CreateStayRequest.java    |  49 +++
 .../java/com/pawcare/dto/DailyReportResponse.java  |  95 +++++
 .../java/com/pawcare/dto/RescheduleHistoryResponse.java |  21 ++
 .../java/com/pawcare/dto/RescheduleLogResponse.java     |  70 ++++
 .../java/com/pawcare/dto/RescheduleRequest.java    |  13 +
 .../java/com/pawcare/dto/RescheduleResponse.java   |  28 ++
 .../java/com/pawcare/entity/RescheduleLog.java     |  95 +++++
 .../src/main/java/com/pawcare/entity/Stay.java     | 163 +++++++++
 .../java/com/pawcare/exception/ApiException.java   |  16 +
 .../pawcare/exception/GlobalExceptionHandler.java  |  38 ++
 .../main/java/com/pawcare/model/KennelType.java    |  16 +
 .../main/java/com/pawcare/model/StayStatus.java    |   7 +
 .../repository/RescheduleLogRepository.java        |   9 +
 .../com/pawcare/repository/StayRepository.java     |  31 ++
 .../java/com/pawcare/service/ReportService.java    |  64 ++++
 .../main/java/com/pawcare/service/StayService.java | 258 ++++++++++++++
 .../src/main/java/com/pawcare/util/DateParser.java |  27 ++
 .../pawcare/controller/ReportControllerTest.java   |  61 ++++
 .../controller/StayControllerProblem1Test.java     |  76 ++++
 .../controller/StayControllerProblem2Test.java     |  79 +++++
 .../controller/StayControllerProblem3Test.java     |  91 +++++
 .../com/pawcare/service/ReportServiceTest.java     |  80 +++++
 .../pawcare/service/StayServiceProblem1Test.java   | 183 ++++++++++
 .../pawcare/service/StayServiceProblem2Test.java   | 234 ++++++++++++
 .../pawcare/service/StayServiceProblem3Test.java   | 141 ++++++++
 .../test/java/com/pawcare/util/DateParserTest.java |  35 ++
 pawcare-clinic/database/init.sql                   |  18 +-
 pawcare-clinic/frontend/src/App.jsx                | 395 ++++++++++++++++++---
 pawcare-clinic/frontend/src/styles.css             |  37 +-
 pawcare-clinic/frontend/vite.config.js             |   2 +-
 36 files changed, 2771 insertions(+), 63 deletions(-)

$ git status
On branch main
Your branch is ahead of 'origin/main' by 6 commits.
  (use "git push" to publish your local commits)

nothing to commit, working tree clean

# Kiểm tra không có .env, node_modules, build/, .gradle/, dist/ bị track trong Git:
$ git ls-files | grep -E "(\.env$|node_modules/|backend/build/|backend/\.gradle/|frontend/dist/)" || echo "CLEAN"
CLEAN
```
