Kế hoạch chia rõ 5+ commit sạch, có lệnh curl và git chạy trực tiếp trên Ubuntu 26 để bạn kiểm chứng thực tế và dán thẳng bằng chứng vào submission.md.   Markdown# PawCare Clinic — Execution & Verification Plan (Ubuntu 26)

## Step 0: Repo Setup, Baseline Commit & Environment Check (10 min)
1. Initialize Git repo (if not yet initialized), ensure `.gitignore` ignores `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
2. Check `git status` — confirm `.env` is NOT listed as untracked/staged.
3. Make the **baseline commit** BEFORE editing any code:
   ```bash
   git add .
   git commit -m "chore: initial starter kit baseline"
Add AGENTS.md, docs/SPEC.md, and docs/PLAN.md, then commit:Bashgit add AGENTS.md docs/
git commit -m "docs: add project rules, specification, and execution plan"
Load MySQL seed data and verify /api/health:Bashmysql -u root -p < pawcare-clinic/database/init.sql
cd pawcare-clinic/backend && PAWCARE_TODAY=2026-12-20 gradle bootRun
# In another terminal:
curl -s http://localhost:8080/api/health
# Expected: {"ok":true,"today":"2026-12-20"}
Step 1: Schema, Entities, Repositories & Global Exception Handling (20 min)Update pawcare-clinic/database/init.sql: add new columns with defaults to stays and CREATE TABLE reschedule_logs, keeping the 9 INSERT rows intact.Check pawcare-clinic/backend/src/main/resources/application.properties: ensure spring.jpa.hibernate.ddl-auto=update.Create backend foundation under com.pawcare:model/KennelType.java, model/StayStatus.javaentity/Stay.java, entity/RescheduleLog.javarepository/StayRepository.java, repository/RescheduleLogRepository.javaexception/ApiException.java, exception/GlobalExceptionHandler.java (returns { "error": "..." })util/DateParser.java (uuuu-MM-dd + ResolverStyle.STRICT)Re-run mysql -u root -p < pawcare-clinic/database/init.sql and verify gradle compileJava passes cleanly.Step 2: Problem 1 — Core Stay APIs (25 min)Implement dto/CreateStayRequest.java, service/StayService.java (list/filter, create, cancel), controller/StayController.java.Verify with real curl commands (save outputs for submission.md Section 2):Bash# 1. Filter with spaces & case-insensitivity
curl -i "http://localhost:8080/api/stays?petName=%20milo%20"
# 2. Invalid status -> 400
curl -i "http://localhost:8080/api/stays?status=UNKNOWN"
# 3. Create valid stay -> 201
curl -i -X POST http://localhost:8080/api/stays -H "Content-Type: application/json" \
  -d '{"petName":"Tom","ownerName":"Nguyen An","kennelType":"SMALL","checkInDate":"2026-12-24","nights":2}'
# 4. Invalid calendar date -> 400
curl -i -X POST http://localhost:8080/api/stays -H "Content-Type: application/json" \
  -d '{"petName":"Tom","ownerName":"Nguyen An","kennelType":"SMALL","checkInDate":"2026-02-31","nights":2}'
# 5. Full SMALL capacity on 2026-12-26 -> 409
curl -i -X POST http://localhost:8080/api/stays -H "Content-Type: application/json" \
  -d '{"petName":"Chip","ownerName":"Le Binh","kennelType":"SMALL","checkInDate":"2026-12-26","nights":1}'
# 6. Cancel already CANCELLED stay #4 -> 409
curl -i -X POST http://localhost:8080/api/stays/4/cancel
# 7. Cancel non-existent stay #999 -> 404
curl -i -X POST http://localhost:8080/api/stays/999/cancel
Commit:Bashgit add pawcare-clinic/database/init.sql pawcare-clinic/backend/
git commit -m "feat(backend): implement core stay management APIs (Problem 1)"
Step 3: Problem 2 — Reschedule & History APIs (25 min)Implement dto/RescheduleRequest.java, dto/RescheduleResponse.java, StayService.rescheduleStay(), StayService.getRescheduleHistory(), and endpoints POST /api/stays/{id}/reschedule + GET /api/stays/{id}/reschedules.Reset DB (mysql -u root -p < pawcare-clinic/database/init.sql) and run real tests (save outputs for submission.md Section 3):Bash# 1. Fee 0% (#1 Milo: 2026-12-25 -> 2026-12-27, 5 days before)
curl -i -X POST http://localhost:8080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-27"}'
# 2. Fee 15% (#2 Bong: 2026-12-22 -> 2026-12-29, 2 days before => fee 90000)
curl -i -X POST http://localhost:8080/api/stays/2/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
# 3. Fee 30% + LARGE/SMALL separation (#3 Lucky LARGE: 2026-12-20 -> 2026-12-26 => fee 150000, succeeds despite 4 SMALL)
curl -i -X POST http://localhost:8080/api/stays/3/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-26"}'
# 4. Block full SMALL capacity (#1 SMALL -> 2026-12-26 => 409)
curl -i -X POST http://localhost:8080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-26"}'
# 5. 2nd reschedule on #1 succeeds, 3rd reschedule -> 409
curl -i -X POST http://localhost:8080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-28"}'
curl -i -X POST http://localhost:8080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-30"}'
# 6. Invalid status (#4 -> 409), past date -> 400, same date -> 400
curl -i -X POST http://localhost:8080/api/stays/4/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
curl -i -X POST http://localhost:8080/api/stays/2/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-19"}'
curl -i -X POST http://localhost:8080/api/stays/2/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
# 7. Fetch persisted history
curl -i http://localhost:8080/api/stays/1/reschedules
Commit:Bashgit add pawcare-clinic/backend/
git commit -m "feat(backend): add reschedule fee calculation and history persistence (Problem 2)"
Step 4: Problem 3 — Complete Stay & Daily Report APIs (20 min)Implement dto/CompleteStayRequest.java, dto/DailyReportResponse.java, StayService.completeStay(), ReportService.getDailyReport() (or in StayService), and ReportController.Verify with real curl calls right after Step 3 state (where #2 is on 2026-12-29 with totalFee=90000 and #3 is LARGE on 2026-12-26) — save outputs for submission.md Section 4:Bash# 1. Complete #2 with PAW10 -> discount=60000, finalAmount=630000
curl -i -X POST http://localhost:8080/api/stays/2/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"PAW10"}'
# 2. Reject invalid loyaltyCode -> 400
curl -i -X POST http://localhost:8080/api/stays/6/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"BADCODE"}'
# 3. Reject PAW10 on 1-night stay (#6) -> 400
curl -i -X POST http://localhost:8080/api/stays/6/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"PAW10"}'
# 4. Block cancel & reschedule after COMPLETED (#2) -> 409
curl -i -X POST http://localhost:8080/api/stays/2/cancel
curl -i -X POST http://localhost:8080/api/stays/2/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-30"}'
# 5. Daily reports for 2026-12-29 and 2026-12-26
curl -i "http://localhost:8080/api/reports/daily?date=2026-12-29"
curl -i "http://localhost:8080/api/reports/daily?date=2026-12-26"
# 6. Missing / invalid date -> 400
curl -i "http://localhost:8080/api/reports/daily"
curl -i "http://localhost:8080/api/reports/daily?date=2026-02-31"
Commit:Bashgit add pawcare-clinic/backend/
git commit -m "feat(backend): add stay completion with PAW10 and daily report (Problem 3)"
Step 5: Frontend React Integration & Build Verification (25 min)Update pawcare-clinic/frontend/src/App.jsx (and styles.css if needed):Auto-load stays via GET /api/stays on mount; wire Filter button & form submit to POST /api/stays.Add row actions for BOOKED stays: Huỷ (cancel), Đổi ngày (date input + submit -> show fee & reload), Hoàn tất (optional loyaltyCode input + submit -> show discount/finalAmount & reload).Add Lịch sử button on every stay to display GET /api/stays/{id}/reschedules in a panel/card.Display discount and finalAmount for COMPLETED stays.Wire Xem báo cáo to GET /api/reports/daily?date=... and render SMALL/LARGE capacity + 5 revenue metrics.Show server { "error": "..." } messages cleanly in banner.Test full UI flow in browser (http://localhost:5173), reload page (F5) to confirm MySQL persistence, check DevTools Console has zero errors.Build check:Bashcd pawcare-clinic/frontend && npm install && npm run build
Commit:Bashgit add pawcare-clinic/frontend/
git commit -m "feat(frontend): integrate stays, reschedule history, completion, and daily report UI"
Step 6: Problem 4 Review, submission.md & Final Git Audit (15 min)Fill submission.md with:List of docs (AGENTS.md, docs/SPEC.md, docs/PLAN.md)Real terminal outputs from Steps 2–4Problem 4 analysis table (sample-agent.diff)Output of git log --oneline, git log --stat -n 5, git status, and npm run buildReset database back to clean 9 seed rows (mysql -u root -p < pawcare-clinic/database/init.sql) or leave ready for grading, and verify:Bashgit status
git log --oneline
git diff --stat HEAD~4..HEAD
# Confirm .env, node_modules, build/ are NOT tracked:
git ls-files | grep -E "(\.env$|node_modules|backend/build|backend/\.gradle)" || echo "CLEAN"
Final commit & push:Bashgit add submission.md
git commit -m "docs: complete submission evidence and sample-agent.diff review"
git push -u origin main

---

## 4. Phân tích chi tiết Vấn đề 4 (`sample-agent.diff`) — 15 điểm

Trong tệp `sample-agent.diff`, có **3 lỗi logic/hồi quy nghiêm trọng** (kèm 1 thiếu sót trực tiếp ở dòng trả về cuối cùng)[cite: 9]. Dưới đây là bảng đã chuẩn hóa để bạn điền thẳng vào mục **5. Phản biện mã agent** trong `submission.md`[cite: 8]:

| STT | Vị trí / Đoạn mã lỗi | Hậu quả khi chạy thực tế | Cách sửa đúng |
|---|---|---|---|
| **1** | **`cancelStay(Long stayId)`** — dòng bị xoá (`-89` đến `-91`): agent đã xoá khối kiểm tra `if (stay.getStatus() != StayStatus.BOOKED) { throw new ApiException(HttpStatus.CONFLICT, ...); }`. | Lỗi hồi quy (regression) do sửa lan ngoài phạm vi: mọi đơn đã `CANCELLED` (như `#4`) hoặc đã `COMPLETED` và chốt thanh toán (như `#5`) đều có thể bị huỷ lại và đổi trạng thái thành `CANCELLED` thay vì trả về `409 Conflict`, làm sai lệch toàn bộ thống kê doanh thu và vi phạm quy tắc khoá đơn sau khi hoàn tất. | Khôi phục nguyên vẹn điều kiện kiểm tra `if (stay.getStatus() != StayStatus.BOOKED)` ném `ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled")` và không chỉnh sửa `cancelStay` khi đang làm chức năng đổi lịch. |
| **2** | **`rescheduleStay(...)`** — dòng kiểm tra sức chứa: `long usedCapacity = stayRepository.countByCheckInDateAndStatus(newDate, StayStatus.BOOKED);` | Đếm gộp chung cả hai loại chuồng `SMALL` và `LARGE` thay vì tách riêng từng loại. Khi ngày `2026-12-26` đã có 4 đơn `SMALL` (`#6`–`#9`) nhưng còn trống hoàn toàn 4/4 chỗ `LARGE`, đơn `LARGE` (như `#3 Lucky`) đổi sang ngày này sẽ bị từ chối nhầm bằng lỗi `409`; ngược lại cũng làm sai logic kiểm soát sức chứa thực tế của từng khu chuồng. | Đổi sang truy vấn tách riêng theo loại chuồng của đơn hiện tại: `stayRepository.countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), StayStatus.BOOKED)`. |
| **3** | **`rescheduleStay(...)`** — dòng tính số ngày báo trước và trả kết quả: `long daysBefore = ChronoUnit.DAYS.between(stay.getCheckInDate(), newDate);` (đồng thời thiếu kiểm tra ngày mới `< TODAY`, trùng ngày cũ, đơn quá hạn `< 0` ngày, và cuối hàm trả `List.of()` mà không lưu `reschedule_logs`). | Tính sai hoàn toàn phí đổi lịch vì lấy khoảng cách giữa *ngày nhận chuồng cũ* và *ngày mới* thay vì từ `TODAY` đến *ngày nhận chuồng cũ* (ví dụ đổi đơn `#3` ngay ngày nhận chuồng `2026-12-20` sang `2026-12-26` ra `daysBefore = 6` -> miễn phí `0 VND` thay vì phí `30%` = `150.000 VND`; đổi sớm hơn ngày cũ còn ra số âm -> miễn phí sai). Ngoài ra còn cho phép đổi sang ngày quá khứ/trùng ngày cũ hoặc đơn đã quá hạn, và không lưu lịch sử vào bảng `reschedule_logs` nên tải lại trang sẽ mất toàn bộ lịch sử đổi lịch. | 1) Kiểm tra ngày mới hợp lệ (`!newDate.isBefore(today)` và `!newDate.equals(stay.getCheckInDate())`, vi phạm trả `400`).<br>2) Tính đúng `long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());`, nếu `daysBefore < 0` trả `409`.<br>3) Lưu bản ghi vào bảng `reschedule_logs` (`oldDate`, `newDate`, `daysBefore`, `fee`, `rescheduledOn = today`) qua `rescheduleLogRepository.save(...)` và trả về danh sách lịch sử thật lấy từ DB thay vì `List.of()`.[cite: 1, 9] |

> **Mẹo ăn chắc điểm tối đa Mục B:** Gộp phần `List.of()` (không lưu `reschedule_logs`) ngay trong dòng 3 như bảng trên giúp bạn giữ đúng cấu trúc 3 dòng của `submission.md` mà vẫn bao phủ trọn vẹn 100% lỗi có trong `sample-agent.diff`[cite: 8, 9].

### Bước tiếp theo gợi ý cho bạn trên Antigravity IDE
1. Tạo 3 tệp `AGENTS.md`, `docs/SPEC.md`, `docs/PLAN.md` theo đúng nội dung trên và tạo **commit gốc + commit docs** ngay từ đầu[cite: 1].
2. Trong Antigravity IDE, ra lệnh thực thi **từng Step một** (Step 1 → Step 2 → Step 3 → Step 4 → Step 5), sau mỗi Step tự chạy lại nhóm lệnh `curl` trong `docs/PLAN.md`, lưu kết quả thật vào `submission.md` rồi mới commit.

Nếu bạn muốn mình kiểm tra giúp `application.properties` hoặc viết luôn prompt ngắn để giao từng Step cho Antigravity IDE tránh sửa lan, cứ gửi mình hỗ trợ tiếp.