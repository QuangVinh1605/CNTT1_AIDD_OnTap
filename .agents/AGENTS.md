# AGENTS.md — PawCare Clinic Project Rules

## 1. Hard Safety & Scope Guardrails (NEVER VIOLATE)
- NEVER read, open, print, modify, or stage `.env`.
- NEVER modify `sample-agent.diff` (used strictly for Problem 4 code review).
- NEVER commit `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, or `frontend/dist/`.
- NEVER change the default system date `PAWCARE_TODAY` (`2026-12-20`). Always read it via `@Value("${pawcare.today:2026-12-20}")` (same mechanism as `HealthController`).
- NEVER delete rows from the `stays` table when cancelling; only transition `status` to `CANCELLED`.
- NEVER edit unrelated methods when implementing a feature (e.g., do not touch `cancelStay` while implementing `rescheduleStay`).

## 2. Tech Stack & Code Conventions
- Backend: Java 17, Spring Boot 3.3.5, Spring Web, Spring Data JPA, MySQL 8 (Gradle). Do NOT add Lombok or unnecessary external dependencies.
- Frontend: React 18 + Vite (JavaScript/JSX). Keep using existing `fetch("/api/...")` calls and camelCase JSON fields matching `App.jsx`.
- Naming: All new files, classes, methods, variables, JSON keys, and MySQL columns MUST use clear, meaningful English names.
  - Database columns: `snake_case` (`reschedule_count`, `total_fee`, `loyalty_code`, `final_amount`).
  - Java & JSON fields: `camelCase` (`rescheduleCount`, `totalFee`, `loyaltyCode`, `finalAmount`).

## 3. Verifiable Engineering Rules
- **Strict Date Parsing:** Parse all `YYYY-MM-DD` strings with `DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)` so invalid calendar dates like `2026-02-31` are rejected with HTTP `400`.
- **Uniform Error Format:** All `400`, `404`, and `409` responses MUST return JSON `{ "error": "<clear message>" }` via a centralized `@RestControllerAdvice` (`GlobalExceptionHandler`).
- **Capacity Separation:** Capacity (max `4` `BOOKED` stays per day) MUST always be queried by BOTH `checkInDate` AND `kennelType` (`SMALL` and `LARGE` counted independently).
- **Reschedule Fee Formula:** `daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate())` — NEVER between old date and new date.
- **Persistence First:** Every state change (`stays` updates and `reschedule_logs` inserts) MUST be committed inside `@Transactional` methods and survive page reloads.
- **No Unverified Claims:** After every implementation step, run real commands (`gradle bootRun`, `curl`, `npm run build`, `git diff --stat`) and record actual outputs before moving on.