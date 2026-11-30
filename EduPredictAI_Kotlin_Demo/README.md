# EduPredictAI — Kotlin demonstration build

A compact capstone demo aligned with the Phase I proposal and Phase II feature description.

## Technology
- Backend: Kotlin + Ktor (REST API) with local SQLite persistence.
- Frontend source: Kotlin/JS (compiled to browser JavaScript).
- Browser UI: HTML/CSS resources with Kotlin/JS event handling and API calls.
- SQLite is bundled through the JDBC driver; no separate database server is needed.

## Requirements
- JDK 21
- Gradle 8.10+ (or add/use the Gradle wrapper from your existing project)
- Internet on first build so Gradle can download dependencies.

## Run on Windows
Open two terminals in this folder.

Terminal 1 — Kotlin backend:
```powershell
gradle :backend:run
```
Wait for the API to start on http://localhost:8080.

Terminal 2 — Kotlin/JS frontend development server:
```powershell
gradle :frontend:jsBrowserDevelopmentRun
```
Open the local URL printed by Gradle/webpack (usually http://localhost:8081).

If you already have a Gradle wrapper, use `.\gradlew` instead of `gradle`.

## Demo sequence
1. Show the dashboard metrics and five seeded demonstration records.
2. Search for "Ananya" to show live filtering.
3. Click Add Student; enter attendance, marks, assignment completion and study hours.
4. Save the record. The Kotlin backend validates it and calculates performance band, risk level, contributing factors and recommendation.
5. Delete the newly added record.
6. Explain the transparent baseline:
   - Weighted score = marks 50% + attendance 25% + assignment completion 15% + normalized study hours 10%.
   - High risk if attendance <75% OR marks <50%.
   - Medium risk if attendance <85%, marks <65%, assignments <70%, or study hours <2/day.
   - Otherwise low risk.
   - Performance bands: Excellent (80+), Good (70–79), Average (60–69), Needs Improvement (<60).

## API endpoints
- `GET /api/health`
- `GET /api/students?q=search-term`
- `GET /api/summary`
- `POST /api/students`
- `DELETE /api/students/{id}`

## Important demo limitation
Student records are saved to `backend/data/edupredict.db` and remain available after restarting the backend. The database file is created automatically and is ignored by Git. The `/api/health` response reports whether the SQLite connection is available. The predictor is an explainable rule-based baseline, not a trained machine-learning model. The results are decision-support indicators for faculty review, not guaranteed outcomes. This is intentionally scoped as a working academic demonstration, not a production deployment.

## About the supplied ZIP
The supplied archive had Gradle/React/Vite configuration and PDFs but did not include the original `src` frontend source folder. This demo therefore recreates the key Phase II-described workflow instead of modifying unavailable components.
