# Engineering Drawing Analyzer & Revision Diff Engine — Architecture

## 1. System Overview

The **Engineering Drawing Analyzer** is a full-stack vertical slice for ingesting 2D engineering blueprints, extracting structured manufacturing metadata (Title Block, Bill of Materials, and Callouts/Tolerances) with spatial bounding boxes, supporting human-in-the-loop corrections with an audit trail, and computing hybrid structural + visual diffs between drawing revisions.

    +-------------------------------------------------------------------------+
    |                    React + Vite Frontend (Port 5173)                    |
    |  * Pan & Zoom Canvas (react-zoom-pan-pinch)                             |
    |  * Percentage-Mapped CSS Bounding-Box Overlays (BOM, Callout, Diff)     |
    |  * Inline BOM Editor & Revision Comparison Inspector                    |
    +------------------------------------+------------------------------------+
                                         | REST (JSON / Multipart)
                                         v
    +-------------------------------------------------------------------------+
    |                 Spring Boot 4.2 / Java 21 API (Port 8080)               |
    |                                                                         |
    |  DrawingController ---> DrawingService ---> @Async Extraction Worker    |
    |         |                     |                        |                |
    |         v                     |                        v                |
    |    DiffService ---------------+-------------> GeminiVisionService       |
    |  (Deterministic BOM Diff      |              (Structured JSON + Retry/  |
    |   + Visual Diff Dispatch)     |               Exponential Backoff)      |
    +---------------+---------------+------------------------+----------------+
                    | JPA / Hibernate                        | HTTPS
                    v                                        v
    +-------------------------------+        +--------------------------------+
    |      PostgreSQL 16 (DB)       |        |    Google Gemini Vision API    |
    |  * drawings                   |        |  * Multimodal Extraction       |
    |  * extraction_jobs            |        |  * Two-Image Visual Comparison |
    |  * bom_items / callouts       |        |  * Strict JSON Schema Mode     |
    |  * audit_logs                 |        +--------------------------------+
    +-------------------------------+

---

## 2. Core Architectural Decisions & Trade-Offs

### 2.1 Multimodal VLM Extraction vs. Traditional OCR + Rule Pipelines
* **Decision:** Use the Gemini Vision API with `responseMimeType: "application/json"` and low temperature (`0.1`) to extract Title Blocks, BOM tables, and dimension/tolerance callouts in a single pass.
* **Why:** Engineering drawings vary widely in layout (ASME vs. ISO title blocks, rotated text, leader lines, stacked tolerances like `+/- 0.05 mm`). Traditional OCR (Tesseract/PaddleOCR) requires brittle layout heuristics to associate a callout with its leader line or parse multi-column BOM tables. A multimodal VLM understands visual hierarchy natively.
* **Trade-off:** Introduces external API latency (2-6s per drawing) and non-zero token cost, and requires deterministic validation and human-in-the-loop overrides for mission-critical manufacturing data.

### 2.2 Asynchronous Job Processing (`202 Accepted` + Polling)
* **Decision:** `POST /api/drawings/upload` persists the image and creates an `ExtractionJob` (`PENDING`), dispatches extraction via Spring `@Async`, and returns `202 Accepted` immediately. The frontend polls `GET /api/jobs/{jobId}` every 2 seconds until `COMPLETED` or `FAILED`.
* **Why:** VLM calls can take several seconds and occasionally hit transient rate limits. Blocking HTTP servlet threads risks gateway timeouts and degrades responsiveness.
* **Trade-off:** Polling adds minor request overhead compared to WebSockets/SSE, but keeps the MVP stateless and trivial to proxy behind standard load balancers.

### 2.3 Normalized `0-1000` Coordinate Mapping
* **Decision:** The extraction prompt enforces normalized `[x, y, width, height]` coordinates on a `0-1000` grid (origin at top-left). The React canvas converts these directly to CSS percentages (`left: x / 10 %`, `top: y / 10 %`).
* **Why:** Decouples stored coordinates from image resolution, browser viewport size, and CSS scaling. When users zoom (`0.5x-6x`) or pan inside `react-zoom-pan-pinch`, the overlay boxes scale natively with the image container with zero manual matrix math.
* **Trade-off:** Relies on the VLM's spatial grounding precision; on extremely dense A0/A1 sheets with tiny text, bounding boxes may have minor pixel drift unless tiled (see Section 6).

### 2.4 Hybrid Revision Diffing (Deterministic + Visual)
* **Decision:** Split revision comparison (`DiffService`) into two complementary pipelines:
  1. **Deterministic BOM Diff (Java):** Maps `BomItem` records by `itemNumber` and computes exact `ADDED`, `REMOVED`, and `MODIFIED` (`quantity`, `materialSpec`) deltas in-memory against PostgreSQL.
  2. **Visual / Geometric Diff (Gemini Vision):** Sends both Revision A and Revision B images to Gemini to detect geometric additions/removals (e.g., new bolt holes, added ribs) and updated callout/note text, returning `0-1000` bounding boxes anchored to Revision B.
* **Why:** LLMs should never be trusted for exact tabular arithmetic or set diffs when structured database records already exist. Conversely, pixel-wise image subtraction (e.g., raw OpenCV diff) produces massive false positives whenever a drawing shifts by a few pixels or changes scale. Combining deterministic tabular diffing with semantic visual diffing gives the best of both worlds.

### 2.5 Human-in-the-Loop Editing & Immutable Audit Trail
* **Decision:** Engineers can edit any extracted BOM row inline (`PATCH /api/bom/{itemId}`). Every modified field generates an immutable `AuditLog` record (`entityType`, `fieldName`, `oldValue`, `newValue`, `editedBy`, `editedAt`).
* **Why:** Automated extraction in manufacturing/CAD workflows requires traceability. Logging every override preserves accountability and creates a labeled feedback dataset for future prompt tuning or model evaluation.

### 2.6 API Resilience
* **Decision:** `GeminiVisionService` implements exponential backoff retries (3 attempts, starting at `2000ms` and doubling) specifically for transient HTTP `429` (rate limit) and `503` (service unavailable) responses. Non-retryable `4xx` errors fail fast and record the error message on the `ExtractionJob`.

---

## 3. Data Model (PostgreSQL 16)

| Table | Purpose | Key Columns |
| :--- | :--- | :--- |
| `drawings` | Master blueprint record & Title Block metadata | `id`, `file_name`, `file_path`, `image_width`, `image_height`, `part_number`, `revision_code`, `material`, `scale`, `units`, `author_date` |
| `extraction_jobs` | Async processing state machine | `id` (UUID), `drawing_id`, `status` (`PENDING`/`PROCESSING`/`COMPLETED`/`FAILED`), `retry_count`, `error_message` |
| `bom_items` | Extracted Bill of Materials rows with spatial coords | `id`, `drawing_id`, `item_number`, `parent_item_number`, `part_name`, `quantity`, `material_spec`, `bbox_x/y/w/h` |
| `callouts` | Dimensions, tolerances, and manufacturing notes | `id`, `drawing_id`, `callout_type` (`DIMENSION`/`TOLERANCE`/`NOTE`), `text_value`, `bbox_x/y/w/h` |
| `audit_logs` | Immutable log of human overrides | `id`, `drawing_id`, `entity_id`, `entity_type`, `field_name`, `old_value`, `new_value`, `edited_by`, `edited_at` |

---

## 4. REST API Contract

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/api/drawings/upload` | Uploads a 2D image, creates a `Drawing` + `ExtractionJob`, triggers async extraction (`202 Accepted`). |
| `GET` | `/api/jobs/{jobId}` | Polls extraction status (`PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`). |
| `GET` | `/api/drawings` | Lists all uploaded drawings. |
| `GET` | `/api/drawings/{id}` | Returns full `DrawingResponse` (title block, BOM items, callouts, audit logs). |
| `GET` | `/api/drawings/{id}/image` | Streams the stored blueprint image for the canvas viewer. |
| `PATCH` | `/api/bom/{itemId}` | Updates a BOM item and appends field-level changes to `audit_logs`. |
| `POST` | `/api/diff` | Accepts `{ revADrawingId, revBDrawingId }` and returns `bomChanges` + `visualChanges`. |

---

## 5. Known Limitations (MVP Scope)

* **2D Raster Input Only:** Currently supports PNG/JPEG blueprints. Multi-page PDFs and native CAD formats (DXF, DWG, STEP) are out of scope for the 3-hour vertical slice.
* **Local Filesystem Storage:** Uploaded drawings are written to local disk (`app.upload-dir`), which does not survive ephemeral container restarts without a mounted volume.
* **In-Process Async Execution:** Spring's `@Async` uses an in-memory thread pool. If the JVM restarts mid-extraction, in-flight jobs remain stuck in `PROCESSING` until reconciled.
* **Single-Pass Full-Sheet Inference:** Large-format architectural/mechanical sheets (A0/E-size) downscaled to a single VLM input can lose legibility on fine tolerance text.
* **No Authentication / RBAC:** `editedBy` is currently passed from the client (`engineer_1`) rather than extracted from an authenticated JWT/session principal.

---

## 6. Production Scaling Roadmap

1. **Durable Job Queue & Worker Pool:** Replace `@Async` with a persistent message broker (Apache Kafka or RabbitMQ) and dedicated stateless extraction workers with dead-letter queues (DLQ) for failed drawings.
2. **Object Storage & CDN:** Move raw blueprints and rendered tiles from local disk to S3/GCS/MinIO using presigned URLs for direct browser-to-storage uploads and downloads.
3. **Tiled High-Resolution Inference & Vector Parsing:**
   * For **vector PDFs/DXFs**, extract exact text strings and geometric primitives natively before invoking the VLM, cutting token usage and eliminating OCR errors.
   * For **scanned raster sheets**, slice into overlapping high-DPI quadrants (with a full-sheet overview pass for context) and merge bounding boxes via Non-Maximum Suppression (NMS).
4. **Geometric Alignment for Visual Diffs:** Introduce OpenCV feature-matching (ORB/SIFT homography alignment) prior to visual diffing so rotated or slightly scaled scans align pixel-for-pixel before semantic diff classification.
5. **Security & Concurrency:** Add OAuth2/OIDC authentication (deriving `editedBy` from the verified token), optimistic locking (`@Version`) on `BomItem` to prevent lost updates during concurrent reviews, and per-tenant rate limiting.