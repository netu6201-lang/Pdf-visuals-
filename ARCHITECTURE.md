# Visual Archive — System Architecture & Bridge Contract

## 1. Modular Package Architecture

Visual Archive is organized into strictly decoupled feature boundaries inside `:app`, mirroring the core architectural domains:

```
Android Application (MainActivity · Adaptive NavigationBar / NavigationRail)
├── ui/                  # Library, Saved Boards, Editorial Theme & Shared Badges
├── pdf_reader/          # Native PdfRenderer LRU session + Smart Reader UI
├── pdf_processing/      # Storage Access Framework importer + PDFBox text/paragraph extractor
├── ai_provider/         # AiProvider interface, Schema v1.0, SchemaValidator, MockAiProvider
├── termux_bridge/       # OkHttp HTTP/SSE adapter (OpenCode REST + OpenAI-Compatible)
├── visual_engine/       # Explore host, BoardFactory, Comparison Board, Cause & Effect
├── investigation_board/ # Interactive zoom/pan dark corkboard canvas + PNG MediaStore exporter
├── timeline/            # Parallel-track chronological timeline with uncertainty indicators
├── atlas/               # OpenStreetMap Leaflet WebView + anti-fabrication gazetteer
├── knowledge_graph/     # Cytoscape.js WebView + offline interactive SVG graph fallback
├── local_database/      # Room SQLite entities, DAOs, ArchiveRepository
└── settings/            # DataStore preferences + Android Keystore AES-256-GCM CryptoVault
```

---

## 2. Local Persistence (Room / SQLite)

All books, cached PDFBox text, validated AI analyses, saved boards, custom nodes/edges, bookmarks, and Q&A history persist locally in `visual_archive.db`:

- `books` — Metadata, SAF URI, cover thumbnail path, total pages, `lastReadPage`, `readingProgress`.
- `page_text_cache` — Cached extracted full text and JSON paragraph arrays per `(bookId, pageNumber)`.
- `page_analyses` — Validated canonical `schema_version: 1.0` JSON responses per page or cross-page range.
- `visual_boards` — Saved Investigation Boards and visualization snapshots.
- `knowledge_nodes` — Draggable evidence cards and pinned manual notes (`posX`, `posY`, `epistemicStatus`, `sourcePages`).
- `knowledge_edges` — Solid source-evidenced threads and dashed inferred/manual connections.
- `bookmarks` — Page bookmarks with custom scholarly notes.
- `book_questions` — Persisted Ask the Book Q&A history and cited pages.

---

## 3. Termux OpenCode HTTP Bridge Contract

Visual Archive supports **two selectable local HTTP protocols** configured in **Bridge Settings**:

### Mode A: OpenCode Custom Bridge REST (`OPENCODE_CUSTOM`)

| Endpoint | Method | Purpose | Expected Response |
|---|---|---|---|
| `/health` | `GET` | Connection & latency check | `{"status":"ok","version":"1.0"}` |
| `/models` | `GET` | Dynamic model discovery | `{"models":[{"id":"model-id","display_name":"Model Name"}]}` |
| `/analyze` | `POST` | Structured page/passage analysis | Raw JSON or `{"result": <Schema v1.0>}` or SSE (`text/event-stream`) |
| `/ask` | `POST` | Grounded Ask the Book Q&A | `{"answer":"...","cited_pages":[142],"epistemic_note":"..."}` |

Authentication (optional): `Authorization: Bearer <token>` (stored AES-256-GCM encrypted in Android Keystore, never logged).

### Mode B: OpenAI-Compatible Local HTTP (`OPENAI_COMPATIBLE`)

- `GET /v1/models` — Discovers models dynamically (`data[].id`).
- `POST /v1/chat/completions` — Sends system + user prompt with optional `stream: true` SSE deltas (`choices[0].delta.content`).

### Reference Companion Termux Bridge (Node.js)

Run inside Termux (`pkg install nodejs`):

```js
// Minimal local Termux HTTP bridge example (binds strictly to 127.0.0.1)
import http from "node:http";
import { execFile } from "node:child_process";

const PORT = process.env.PORT || 8787;
const TOKEN = process.env.BRIDGE_TOKEN || "";

const server = http.createServer(async (req, res) => {
  if (TOKEN && req.headers.authorization !== `Bearer ${TOKEN}`) {
    res.writeHead(401, { "Content-Type": "application/json" });
    return res.end(JSON.stringify({ error: "Unauthorized" }));
  }

  if (req.method === "GET" && req.url === "/health") {
    res.writeHead(200, { "Content-Type": "application/json" });
    return res.end(JSON.stringify({ status: "ok", version: "termux-bridge-1.0" }));
  }

  if (req.method === "GET" && req.url === "/models") {
    // Query your configured OpenCode providers or return installed model IDs
    res.writeHead(200, { "Content-Type": "application/json" });
    return res.end(JSON.stringify({ models: [{ id: "opencode-default", display_name: "OpenCode Active Model" }] }));
  }

  if (req.method === "POST" && (req.url === "/analyze" || req.url === "/ask")) {
    let body = "";
    for await (const chunk of req) body += chunk;
    const payload = JSON.parse(body);
    const prompt = `${payload.system_prompt}\n\n${payload.content}`;

    execFile("opencode", ["run", "--model", payload.model, prompt], { maxBuffer: 8 * 1024 * 1024 }, (err, stdout) => {
      if (err) {
        res.writeHead(500, { "Content-Type": "application/json" });
        return res.end(JSON.stringify({ error: err.message }));
      }
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ output: stdout }));
    });
    return;
  }

  res.writeHead(404);
  res.end();
});

server.listen(PORT, "127.0.0.1", () => console.log(`OpenCode bridge listening on http://127.0.0.1:${PORT}`));
```

---

## 4. Structured JSON Validation (`schema_version: "1.0"`)

`SchemaValidator` enforces strict safety guarantees before rendering:
1. Strips markdown fences (` ```json `) and locates the outermost JSON object.
2. Normalizes `epistemic_status` to `explicit_fact`, `ai_interpretation`, or `uncertain`.
3. Validates `source_pages` against the exact analyzed pages so fabricated page citations are dropped.
4. Rejects out-of-range or placeholder `(0.0, 0.0)` geographic coordinates rather than plotting invented pins.
5. Automatically recommends relevant visualization modes if the model omits `visualization_recommendations`.
