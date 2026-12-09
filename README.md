# Visual Archive

> **Don't just read the book. Investigate the knowledge inside it.**

**Visual Archive** is an offline-first Android PDF reading and visual knowledge investigation environment built with Kotlin, Jetpack Compose, Room, native `PdfRenderer`, bundled `PDFBox-Android`, and a configurable **Termux OpenCode HTTP Bridge**.

Instead of relying on proprietary cloud AI APIs, Visual Archive connects to your own local AI models running inside **OpenCode in Termux** on your Android device (or LAN), validates strict structured JSON responses, and transforms pages or multi-page ranges into six interactive visual investigation workspaces—every card, timeline marker, map pin, graph node, and Q&A citation linked directly back to its exact PDF source page.

---

## Core Capabilities

- **Personal PDF Library (Offline-First)**: Import PDFs via Android Storage Access Framework (zero broad storage permissions), extract title/author metadata & cover thumbnails, search volumes, track reading progress, resume reading, and pin page bookmarks.
- **Smart PDF Reader**: Distraction-free vertical scrolling via Android `PdfRenderer`, pinch zoom & pan, page jump, PDFBox-powered paragraph & custom passage selection, and user-approved cross-page batch analysis.
- **Configurable Termux OpenCode Bridge**:
  - Dual protocol support: **OpenCode Custom Bridge REST** (`/health`, `/models`, `/analyze`, `/ask`) and **OpenAI-Compatible Local HTTP** (`/v1/models`, `/v1/chat/completions`).
  - Dynamic model discovery (no hardcoded model names), SSE streaming progress, configurable timeouts (`15s–300s`), live connection testing, Android Keystore AES-256-GCM encrypted auth token storage, and an explicit **Mock AI Provider** for offline development/testing.
  - Full offline PDF reading when the bridge is disconnected.
- **Visual Transformation Engine (6 Interactive Modes)**:
  1. **Investigation Board**: Signature dark walnut corkboard canvas with zoom/pan, draggable evidence cards, pinned manual notes, red-thread crimson/brass relationship links, node inspector, jump-to-PDF-page, persistent Room saving, and high-res PNG export.
  2. **Historical Timeline**: Chronological spine with parallel tracks, historical periods, uncertainty markers for approximate dates, and source page citations.
  3. **Geographic Atlas**: OpenStreetMap-compatible Leaflet map for verified coordinates + route plotting, alongside an archival gazetteer for ungeocoded locations (never fabricates coordinates).
  4. **Knowledge Graph**: Interactive **Cytoscape.js** network (with self-contained offline SVG fallback), entity-type filtering, and tap-to-inspect source citations.
  5. **Comparison Board**: Side-by-side matrix comparing people, civilizations, philosophies, theories, and events with similarities, differences, conflicts, and interactive entity comparison.
  6. **Cause-and-Effect Diagram**: Directional causal chains distinguishing *Explicit Source Evidence* from *AI Inference*.
- **Cross-Page Intelligence & Ask the Book**: Synthesize multiple analyzed pages into book-wide graphs and ask grounded questions with clickable `[p. N]` citations.
- **Editorial Design System**: Dark Archival Charcoal default theme (warm antique brass + intelligence-room crimson) with Academic Parchment light mode and responsive Phone (`NavigationBar`) / Tablet (`NavigationRail`) layouts.

---

## Termux OpenCode Bridge Quick-Start

Visual Archive does not assume OpenCode already exposes a fixed HTTP server. Run a lightweight local bridge script in Termux (default `http://127.0.0.1:8787`) that forwards structured requests to your `opencode` CLI or local model runtime.

See [`ARCHITECTURE.md`](ARCHITECTURE.md) for the complete HTTP bridge contract and a ready-to-run Node.js Termux companion bridge example.

---

## Documentation

- [`ARCHITECTURE.md`](ARCHITECTURE.md) — Modular system architecture, Room database schema, JSON schema `v1.0`, and Termux Bridge API contract.
- [`BUILD.md`](BUILD.md) — Local Gradle builds, GitHub Actions automated APK builds, and release signing setup.
- [`CHANGELOG.md`](CHANGELOG.md) — Release history.
- [`CONTRIBUTING.md`](CONTRIBUTING.md) — Branching workflow, schema standards, and contribution guidelines.
