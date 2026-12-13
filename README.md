# SkillCraft — Gamified Learning Management System
.
**Tagline:** *Your learning adventure awaits!*

SkillCraft is an English-language, responsive, gamified Learning Management System (LMS) built from scratch according to **SRS v1.2 (Finalized Requirements Baseline)** with a **Mixed Fantasy** visual identity (**Dark Fantasy**, **Light Fantasy**, and **Professional Fantasy**).
 
---

## 1. Architecture & Technology Stack

| Layer | Technology |
| :--- | :--- |
| **Backend** | Java 21 LTS (Eclipse Temurin), Spring Boot 4.2.0 (Spring Framework 7.1, Spring Security 7.2, Hibernate 7, Jackson 3), Pure Java (no Lombok), Nimbus JOSE+JWT (HS256), Apache Tika 3.1.0, Springdoc OpenAPI 3.2.0 |
| **Database & Migrations** | Microsoft SQL Server 2025 Developer (`SkillCraft`), Flyway `12.11.0` (`V1`–`V5`), 30 relational tables, 17 composite FKs, filtered unique indexes, 8 immutability/terminal-state triggers |
| **Email (Dev)** | Mailpit (`localhost:1025` SMTP / `localhost:8025` Web UI) |
| **Frontend** | React 19, TypeScript 5, Vite 7/8, Tailwind CSS v4 (`@tailwindcss/vite` + centralized `@theme` tokens), React Router v7, TanStack Query v5, Axios, `lucide-react` |
| **Typography** | `Audiowide` (Display), `Manrope` (UI & Body), `Rajdhani` (XP, Levels 1–21, Scores, Stats) |

---

## 2. Core Implemented Features (Release 1 — SRS v1.2)

- **Identity, Auth & Sessions (`Phase 5`):** Student & Instructor registration, email verification, BCrypt-12 password hashing, 5-attempt lockout, 15-minute Access JWT + rotated `HttpOnly` Refresh Token cookie with replay-family revocation, 2-hour sliding idle timeout (5-minute DB write throttle + 10-minute video heartbeat), 7-day absolute max, password recovery, verified email change, avatar uploads, instructor approval/re-application workflow, and admin account deactivation with atomic `FR-AUTH-18` cascades.
- **Course Management, Versioning & Discovery (`Phase 6`):** 10 predefined seeded categories (`D7`), instructor course builder (metadata, cover image, lessons with MP4/WebM upload or YouTube/Vimeo allowlisted embed URL, optional PDF/DOCX/PPTX/ZIP materials, 5-question Lesson Checks, gated Exercises, 3-model Final Boss exams), strict pre-submission validator (`P3-C1` single correct option), draft-only deletion (`P3-C4`), immutable approved versions & `v2+` updates preserving `lesson_key` & exercise thresholds (`D2`), unpublish cascades (`FR-COURSE-07`), admin approvals, public catalog search/filter, and student favorites.
- **Enrollments & Adventure Lists (`Phase 7`):** Single persistent academic record per `(student, course)`, request/cancel/approve/reject workflow with immutable `enrollment_request_history`, **Start Adventure** creating Cycle 1 (`Decision 5`), unenroll/re-enroll restoration (`FR-ENR-08`), permanent terminal completion (`P3-C3`), *My Adventures* (alphabetical A–Z), and *Completed Adventures*.
- **Classroom, Assessments & Option A XP Engine (`Phase 8`):** Protected classroom access, authorized `HTTP Range` (`206 Partial Content`) video streaming & protected material downloads, explicit **Mark Video Completed** (`+10 XP`), 5-question Lesson Checks (`>= 4/5` -> `+10 XP`, unlocks Exercise), gated Exercises (`+20 XP`), immutable **Review Practice** (`P3-C2`) for retakes after passing, and application-level `XpLedgerService` enforcing `[0, fixedXp]` net bounds across cycles without double-counting Profile XP.
- **Final Boss, Levels 1–21 & Grade Governance (`Phase 9`):** 3-model random non-repeating Final Boss draw per cycle, hidden failed attempt history (`FR-EXAM-11`), incorrect-answer review (`FR-EXAM-07`), 3rd-failure cycle reset (Cycle `N+1` preserving Cumulative Profile XP), course completion (`+40 XP` bonus, `grades_locked = 1`, numeric **Profile Levels `1–21`** per `D8`), and instructor gradebook with immutable `grade_audit_logs` & `D3` cascading XP deduction/suspension/restoration.
- **Notifications & Immutable Course Ratings (`Phase 10`):** Paginated in-app notifications inbox, unread counter, mark read / mark all read, and post-completion one-time immutable `1–10` course rating updating `courses.average_rating` & `courses.rating_count`.
- **Mixed Fantasy SPA (`Phase 11`):** Standalone React 19 + Tailwind v4 frontend covering Landing, Explore, Course Details, Auth, Student Portal, Classroom, Final Boss Arena, Instructor Studio & Course Builder, and Admin Console with route-level code splitting.

---

## 3. Repository Structure

```text
Skill Craft/
├── backend/                    # Spring Boot 4.2.0 + Java 21 + Flyway V1-V5
│   ├── pom.xml
│   ├── .env.example
│   └── src/
│       ├── main/java/com/skillcraft/
│       │   ├── admin/          # Seeding, admin user/approval endpoints & cascades
│       │   ├── auth/           # Registration, login, sessions, refresh rotation, recovery
│       │   ├── common/         # PageResponse, MessageResponse
│       │   ├── config/         # SecurityConfig, CorsConfig, OpenApiConfig
│       │   ├── course/         # Courses, versions, lessons, materials, discovery, favorites
│       │   ├── enrollment/     # Enrollments, request history, cycles, adventure lists
│       │   ├── exam/           # 3-model Final Boss exam & completion engine
│       │   ├── exception/      # RFC 7807 GlobalExceptionHandler & DomainExceptions
│       │   ├── gradebook/      # Instructor gradebook & audited grade overrides
│       │   ├── health/         # Live DB health probe
│       │   ├── learning/       # Classroom, video completion, checks, exercises, attempts
│       │   ├── media/          # Tika validation, local storage, HTTP Range streaming
│       │   ├── notification/   # In-app notifications inbox & Mailpit email dispatch
│       │   ├── rating/         # Post-completion immutable 1-10 course ratings
│       │   ├── security/       # Nimbus HS256 JWT filter & principal
│       │   ├── user/           # Users, student/instructor profiles, applications
│       │   └── xp/             # Option A XpLedgerService & ProgressionRecalculationService
│       └── main/resources/db/migration/
│           ├── V1__init_identity_sessions_and_media.sql
│           ├── V2__init_categories_courses_and_lessons.sql
│           ├── V3__init_assessments.sql
│           ├── V4__init_enrollments_progress_xp_and_audit.sql
│           └── V5__init_notifications.sql
├── frontend/                   # React 19 + TypeScript + Vite + Tailwind CSS v4
│   ├── public/assets/          # Official SkillCraft logo PNGs & fantasy illustrations
│   └── src/
└── docs/                       # SRS v1.2 PDF & official visual design references
```

---

## 4. Local Setup & Running the Application

### Prerequisites
- **Java 21 LTS** (Eclipse Temurin recommended)
- **Apache Maven 3.9+**
- **Microsoft SQL Server** with Mixed Mode + TCP/IP enabled (local dev instance uses port `1435` and least-privilege user `skillcraft_dev` on database `SkillCraft`)
- **Node.js 22+ / 26 LTS**
- **Mailpit** (for local dev email capture)

### Required Environment Variables (Backend)
See `backend/.env.example` — configure via OS User environment variables (never commit real secrets):
- `SKILLCRAFT_DB_URL` (e.g. `jdbc:sqlserver://localhost:1435;databaseName=SkillCraft;encrypt=true;trustServerCertificate=true`)
- `SKILLCRAFT_DB_USERNAME`
- `SKILLCRAFT_DB_PASSWORD`
- `SKILLCRAFT_JWT_SECRET` (Base64-encoded 256-bit secret)
- `SKILLCRAFT_ADMIN_EMAIL`, `SKILLCRAFT_ADMIN_NAME`, `SKILLCRAFT_ADMIN_PASSWORD`

### Run Mailpit (Dev Email UI: `http://localhost:8025`)
```powershell
mailpit --smtp 127.0.0.1:1025 --listen 127.0.0.1:8025
```

### Run Backend (`http://localhost:8080`)
```powershell
cd backend
mvn package
java -jar target\skillcraft-backend-0.1.0-SNAPSHOT.jar
```
- **Health Check:** `http://localhost:8080/api/v1/health`
- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI Spec:** `http://localhost:8080/v3/api-docs`

### Run Frontend (`http://localhost:5173`)
```powershell
cd frontend
npm install
npm run dev
```

---

## 5. Testing & Quality Verification

- **Backend Unit & Spring Security RBAC Tests:**
  ```powershell
  cd backend
  mvn test
  ```
- **Frontend TypeScript Check & Production Build:**
  ```powershell
  cd frontend
  npm run build
  ```
