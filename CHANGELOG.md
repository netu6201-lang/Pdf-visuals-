# Changelog

All notable changes to **Visual Archive** are documented in this file.

## [1.0.0] - 2026-12-08

### Added
- **Foundation & Design System**: Dark Archival Charcoal and Academic Parchment Light themes, Playfair Display / Plus Jakarta Sans / JetBrains Mono typography, custom adaptive launcher icon, and adaptive Phone (`NavigationBar`) / Tablet (`NavigationRail`) shell.
- **PDF Library & Processing**: Storage Access Framework PDF importer, native `PdfRenderer` vertical reading & LRU bitmap caching, bundled `PDFBox-Android` metadata & paragraph extraction, cached cover thumbnails, search, reading progress, and bookmarks.
- **Local Room Database**: Persistent SQLite tables for books, page text cache, validated page analyses, visual boards, knowledge nodes/edges, bookmarks, and Ask the Book history.
- **Termux OpenCode Bridge & Schema Validation**: Modular `AiProvider` interface supporting both custom OpenCode Bridge REST and OpenAI-compatible local endpoints, SSE streaming, Keystore AES-256-GCM encrypted token storage, dynamic model discovery, strict `schema_version: 1.0` JSON validation, and local extractive `MockAiProvider`.
- **Visual Transformation Engine (6 Modes)**:
  - Interactive dark corkboard **Investigation Board** (zoom, pan, drag cards, manual notes, connect/disconnect threads, save, PNG export).
  - **Timeline Mode** with parallel tracks and uncertain-date indicators.
  - **Geographic Atlas** (OpenStreetMap Leaflet WebView + anti-fabrication gazetteer).
  - **Knowledge Graph** (Cytoscape.js WebView + offline SVG fallback).
  - **Comparison Board** (structured comparisons + interactive entity matrix).
  - **Cause-and-Effect Diagram** (explicit source evidence vs. AI inference).
- **Cross-Page Intelligence & Ask the Book**: User-approved batch range analysis, book-wide analysis merger, and grounded Q&A with clickable PDF source page jumps.
- **Automated Delivery & Tests**: GitHub Actions `.github/workflows/android-build.yml`, unit tests, Robolectric tests, and project documentation.
