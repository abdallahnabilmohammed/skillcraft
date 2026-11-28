# SkillCraft — Gamified Learning Management System (LMS)

SkillCraft is an English-language, responsive, gamified Learning Management System built on **Java 21 LTS**, **Spring Boot 4.2.0**, **Microsoft SQL Server**, and **Flyway** (with a dedicated React + TypeScript + Vite + Tailwind CSS v4 frontend to be initialized separately).

## Project Structure

```text
Skill Craft/
├── backend/        # Spring Boot 4.2.0 REST API + Flyway SQL Server migrations (V1–V5)
├── docs/           # SRS v1.2 baseline (docs/SRS.pdf) and brand/design assets (docs/design/)
├── frontend/       # Reserved for standalone React + TypeScript + Vite frontend phase
└── .gitignore
```

## Prerequisites

- **JDK 21 LTS** (Eclipse Temurin 21, `JAVA_HOME` configured)
- **Apache Maven 3.9+**
- **Microsoft SQL Server** with Mixed Mode Authentication and TCP/IP enabled
- **Mailpit** (for local SMTP email capture on `localhost:1025`, Web UI `http://localhost:8025`)
- **Git**

## Environment Variables (Never Hardcode Secrets)

Configure the following environment variables locally (see [backend/.env.example](backend/.env.example)):

- `SKILLCRAFT_DB_URL` — JDBC URL (e.g., `jdbc:sqlserver://localhost:1435;databaseName=SkillCraft;encrypt=true;trustServerCertificate=true`)
- `SKILLCRAFT_DB_USERNAME` — Dedicated least-privilege SQL Server login (`skillcraft_dev`)
- `SKILLCRAFT_DB_PASSWORD` — Strong secret password (never committed to Git)

## Running the Backend Locally

```powershell
cd backend
mvn spring-boot:run
```

- **Health Check:** `GET http://localhost:8080/api/v1/health`
- **Swagger UI (dev):** `http://localhost:8080/swagger-ui.html`
- **OpenAPI Spec:** `http://localhost:8080/v3/api-docs`

## Running Tests

```powershell
cd backend
mvn test
```
