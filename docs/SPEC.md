# PawCare Clinic — Technical Specification (SPEC)

## 1. System Baseline
- **Backend:** `http://localhost:8080` (Spring Boot 3.3.5, Java 17, MySQL 8 `pawcare_db`)
- **Frontend:** `http://localhost:5173` (React 18 + Vite)
- **System Date (`TODAY`):** `2026-12-20` (configured via `PAWCARE_TODAY` -> `pawcare.today`)
- **Kennel Rates:**
  - `SMALL`: `200,000` VND / night
  - `LARGE`: `250,000` VND / night
- **Daily Capacity:** Maximum `4` `BOOKED` stays per `check_in_date` **per `kennel_type`** (`SMALL` and `LARGE` tracked separately).
- **Seed Data (`database/init.sql` — 9 stays):**
  - `#1` Milo (`SMALL`, `2026-12-25`, 2 nights, 400,000, `BOOKED`) — 5 days before
  - `#2` Bong (`SMALL`, `2026-12-22`, 3 nights, 600,000, `BOOKED`) — 2 days before
  - `#3` Lucky (`LARGE`, `2026-12-20`, 2 nights, 500,000, `BOOKED`) — 0 days before
  - `#4` Kiki (`SMALL`, `2026-12-28`, 1 night, 200,000, `CANCELLED`)
  - `#5` Max (`LARGE`, `2026-12-15`, 2 nights, 500,000, `COMPLETED`)
  - `#6`–`#9` Su, Bi, Na, Xoai (`SMALL`, `2026-12-26`, 1 night, 200,000, `BOOKED`) — `SMALL` full (4/4), `LARGE` empty (0/4)

---

## 2. Database Schema Extension (`database/init.sql`)
Keep all 9 seed `INSERT` statements unchanged so data resets cleanly. Extend `stays` with defaults and create `reschedule_logs`:

### Table `stays`
| Column | Type | Constraints / Default | Notes |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | Existing |
| `pet_name` | `VARCHAR(100)` | `NOT NULL` | Existing |
| `owner_name` | `VARCHAR(100)` | `NOT NULL` | Existing |
| `kennel_type` | `VARCHAR(10)` | `NOT NULL` | `SMALL` or `LARGE` |
| `check_in_date` | `DATE` | `NOT NULL` | Existing |
| `nights` | `INT` | `NOT NULL` | 1..30 |
| `total_price` | `INT` | `NOT NULL` | `pricePerNight * nights` |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'BOOKED'` | `BOOKED`, `CANCELLED`, `COMPLETED` |
| `reschedule_count` | `INT` | `NOT NULL DEFAULT 0` | Max 2 |
| `total_fee` | `INT` | `NOT NULL DEFAULT 0` | Cumulative reschedule fees |
| `loyalty_code` | `VARCHAR(50)` | `NULL` | e.g. `PAW10` |
| `discount` | `INT` | `NOT NULL DEFAULT 0` | Applied on completion |
| `final_amount` | `INT` | `NULL` | Set on completion (`totalPrice + totalFee - discount`) |

> **Compatibility safeguard:** Also configure `spring.jpa.hibernate.ddl-auto=update` in `application.properties` so the app still boots and works even if an untouched `init.sql` is loaded. For pre-seeded `COMPLETED` stay `#5` where `final_amount` may be `NULL`, compute effective final amount as `totalPrice + totalFee - discount`.

### Table `reschedule_logs`
| Column | Type | Constraints | Notes |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `stay_id` | `BIGINT` | `NOT NULL`, FK -> `stays(id)` | |
| `old_date` | `DATE` | `NOT NULL` | Previous `check_in_date` |
| `new_date` | `DATE` | `NOT NULL` | New `check_in_date` |
| `days_before` | `INT` | `NOT NULL` | `DAYS.between(TODAY, old_date)` |
| `fee` | `INT` | `NOT NULL` | Fee charged for this reschedule |
| `rescheduled_on` | `DATE` | `NOT NULL` | Equals `TODAY` (`2026-12-20`) |

---

## 3. REST API Contract

All errors return `{ "error": "<message>" }` with appropriate HTTP status (`400`, `404`, `409`).

### Problem 1: Core Stay Management
1. **List & Filter Stays** — `GET /api/stays?petName=&status=`
   - Returns JSON array of stays sorted by `id ASC`.
   - `petName` (optional): trim leading/trailing spaces; if non-empty, case-insensitive substring match (`" milo "` -> matches `"Milo"`).
   - `status` (optional): if omitted or blank -> all statuses. If provided (trimmed), MUST be one of `BOOKED`, `CANCELLED`, `COMPLETED`; otherwise return `400`.
2. **Create Stay** — `POST /api/stays`
   - Request body: `{ "petName": "Tom", "ownerName": "An", "kennelType": "SMALL", "checkInDate": "2026-12-24", "nights": 2 }`
   - Validations (`400`):
     - `petName`, `ownerName`: non-null, non-blank after trim.
     - `kennelType`: strictly `SMALL` or `LARGE`.
     - `checkInDate`: valid strict calendar date `YYYY-MM-DD` and `>= TODAY`.
     - `nights`: integer in `[1, 30]`.
   - Capacity check (`409`): count `BOOKED` where `checkInDate == req.checkInDate` AND `kennelType == req.kennelType`. Reject if `>= 4`.
   - Calculates `totalPrice = (SMALL ? 200000 : 250000) * nights`, saves with `status = BOOKED`, returns `201 Created` with created stay JSON.
3. **Cancel Stay** — `POST /api/stays/{id}/cancel`
   - Stay not found -> `404`.
   - Stay status is `CANCELLED` or `COMPLETED` -> `409`.
   - Updates `status = CANCELLED` (row kept in DB), returns `200 OK` with updated stay JSON.

### Problem 2: Reschedule & History
4. **Reschedule Stay** — `POST /api/stays/{id}/reschedule`
   - Request body: `{ "newDate": "2026-12-29" }`
   - Validation order:
     1. Stay exists -> else `404`.
     2. `stay.status == BOOKED` -> else `409`.
     3. `newDate` is non-blank, valid strict `YYYY-MM-DD`, `>= TODAY`, and `!= stay.checkInDate` -> else `400`.
     4. `daysBefore = ChronoUnit.DAYS.between(TODAY, stay.checkInDate)`: if `daysBefore < 0` -> `409`.
     5. `stay.rescheduleCount >= 2` -> `409`.
     6. Capacity on `newDate` for `stay.kennelType` (`BOOKED`) `>= 4` -> `409`.
   - Fee calculation (rounded to nearest integer via `Math.round`):
     - `daysBefore >= 3` -> `0`
     - `daysBefore == 1 || daysBefore == 2` -> `(int) Math.round(totalPrice * 0.15)`
     - `daysBefore == 0` -> `(int) Math.round(totalPrice * 0.30)`
   - Persists new `reschedule_logs` record, updates `checkInDate = newDate`, `rescheduleCount += 1`, `totalFee += fee`.
   - Returns `200 OK`:
     ```json
     {
       "stay": { "...updated stay..." },
       "fee": 90000,
       "history": [
         { "id": 1, "stayId": 2, "oldDate": "2026-12-22", "newDate": "2026-12-29", "daysBefore": 2, "fee": 90000, "rescheduledOn": "2026-12-20" }
       ]
     }
     ```
5. **Get Reschedule History** — `GET /api/stays/{id}/reschedules`
   - Stay not found -> `404`.
   - Returns `200 OK` with `{ "stayId": id, "history": [...] }` sorted by `id ASC`.

### Problem 3: Complete Stay & Daily Report
6. **Complete Stay** — `POST /api/stays/{id}/complete`
   - Request body (optional/empty allowed): `{ "loyaltyCode": "PAW10" }`
   - Validation:
     1. Stay exists -> else `404`.
     2. `stay.status == BOOKED` -> else `409`.
     3. `loyaltyCode`:
        - `null` or blank after trim -> `discount = 0`, `loyaltyCode = null`.
        - Equals `"PAW10"` (after trim):
          - If `stay.nights < 2` -> `400`.
          - Else `discount = Math.min((int) Math.round(stay.totalPrice * 0.10), 100000)`.
        - Any other non-blank value -> `400`.
   - Sets `finalAmount = totalPrice + totalFee - discount`, `status = COMPLETED`, `discount`, `loyaltyCode`.
   - Returns `200 OK` with updated stay JSON.
7. **Daily Capacity & Revenue Report** — `GET /api/reports/daily?date=YYYY-MM-DD`
   - Missing, blank, or invalid strict date -> `400`.
   - Returns `200 OK`:
     ```json
     {
       "date": "2026-12-29",
       "capacity": {
         "SMALL": { "used": 0, "available": 4, "max": 4 },
         "LARGE": { "used": 0, "available": 4, "max": 4 }
       },
       "revenue": {
         "completedCount": 1,
         "baseRevenue": 600000,
         "totalRescheduleFee": 90000,
         "totalDiscount": 60000,
         "netRevenue": 630000
       }
     }
     ```

---

## 4. Edge Cases Matrix
| Case | Expected HTTP | Expected Behavior |
|---|---|---|
| Filter `petName=" milo "` | `200` | Matches `"Milo"` (`id = 1`) |
| Filter `status=INVALID` | `400` | `{ "error": "..." }` |
| Create with `checkInDate="2026-02-31"` | `400` | Strict date rejection |
| Create with `checkInDate="2026-12-19"` (< TODAY) | `400` | Reject past date |
| Create with `nights=0` or `nights=31` | `400` | Reject out-of-range nights |
| Create `SMALL` on `2026-12-26` (4 `SMALL` booked) | `409` | Capacity full for `SMALL` |
| Create `LARGE` on `2026-12-26` (0 `LARGE` booked) | `201` | Succeeds — `LARGE` is independent |
| Cancel `#4` (`CANCELLED`) or `#5` (`COMPLETED`) | `409` | Reject non-`BOOKED` cancel |
| Cancel `#999` | `404` | Stay not found |
| Reschedule `#1` (`2026-12-25`, 5d before) -> `2026-12-27` | `200` | `fee = 0`, `rescheduleCount = 1` |
| Reschedule `#2` (`2026-12-22`, 2d before) -> `2026-12-29` | `200` | `fee = 90000` (15% of 600,000) |
| Reschedule `#3` (`2026-12-20`, 0d before) -> `2026-12-26` | `200` | `fee = 150000` (30% of 500,000); succeeds since `LARGE` 0/4 |
| Reschedule same stay a 3rd time | `409` | Max 2 reschedules reached |
| Reschedule `SMALL` to `2026-12-26` | `409` | `SMALL` capacity full (4/4) |
| Reschedule to same date / past date / `2026-02-31` | `400` | Invalid new date |
| Reschedule stay with `checkInDate < TODAY` (overdue) | `409` | Cannot reschedule overdue stay |
| Complete `#2` (3 nights, 600k + 90k fee) with `PAW10` | `200` | `discount = 60000`, `finalAmount = 630000` |
| Complete stay with `totalPrice = 1,500,000` & `PAW10` | `200` | `discount` capped at `100000` |
| Complete `#6` (1 night) with `PAW10` | `400` | Requires `>= 2` nights |
| Complete with `loyaltyCode = "VIP50"` | `400` | Invalid loyalty code |
| Cancel or Reschedule after `COMPLETED` | `409` | Locked after completion |
| Daily report missing `date` or `date=2026-02-31` | `400` | Invalid report date |

---

## 5. Out of Scope (Phạm vi không làm)
- Authentication, login, role-based access control, or user accounts.
- Deleting stays permanently (hard delete) or editing `petName` / `ownerName` / `kennelType` / `nights` after creation.
- Multi-night occupancy overlap across consecutive days (capacity is counted strictly by `check_in_date` matching the target day, consistent with seed data `#6`–`#9` and daily report rules).
- Additional promo codes beyond `PAW10`, online payment gateways, email/SMS notifications, or multi-currency formatting.
- Modifying `sample-agent.diff` or changing `PAWCARE_TODAY` default.