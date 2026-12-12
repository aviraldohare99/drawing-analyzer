# Engineering Drawing Analyzer & Revision Diff Engine

A full-stack application for uploading 2D engineering blueprints, extracting structured metadata (Title Block, Bill of Materials, and Callouts/Tolerances) with normalized bounding boxes, editing BOM items with an immutable audit trail, and comparing drawing revisions using hybrid deterministic + visual diffing.

## Tech Stack
- **Backend:** Java 21, Spring Boot 4.2.0, Spring Data JPA, PostgreSQL 16
- **AI / Vision:** Google Gemini Vision API (structured JSON extraction + two-image visual diff with exponential backoff)
- **Frontend:** React 19, Vite, `react-zoom-pan-pinch`
- **Infrastructure:** Docker & Docker Compose

## Quick Start (Docker Compose)

1. Copy `.env.example` to `.env` and add your Gemini API key:

   ```env
   GEMINI_API_KEY=your_key_here
   ```

2. Start PostgreSQL, Spring Boot API, and React UI:

   ```bash
   docker compose up --build
   ```

3. Open the app at `http://localhost:5173` (Backend API runs on `http://localhost:8080`).

## Local Development

1. Start PostgreSQL:

   ```bash
   docker compose up -d postgres
   ```

2. Run the Spring Boot backend (with `GEMINI_API_KEY` set in your environment):

   ```bash
   ./mvnw spring-boot:run
   ```

3. Run the React frontend:

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

## Sample Blueprints & Accuracy Test

- **Generate sample drawings (`rev_a.png` & `rev_b.png`):** Run `SampleBlueprintGenerator.java` to create two controlled 1600x1100 mechanical blueprints with planted BOM, tolerance, and geometric changes.
- **Run extraction accuracy test:**

  ```bash
  ./mvnw test -Dtest=ExtractionAccuracyTest
  ```

## Documentation
See [ARCHITECTURE.md](./ARCHITECTURE.md) for system design, coordinate mapping, hybrid diffing trade-offs, known limitations, and the production scaling roadmap.
