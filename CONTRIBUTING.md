# Contributing to Visual Archive

## Workflow

1. Keep `main` green and buildable at all times.
2. Create a descriptive feature branch for substantial changes (`feat/timeline-zoom`, `fix/pdfbox-ocr-fallback`).
3. Run unit & Robolectric tests locally before opening a pull request:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Ensure GitHub Actions (`Android Build & Test`) passes before merging.

## Core Engineering Rules

- **No Cloud AI Lock-In**: Keep all runtime AI requests routed through the modular `AiProvider` interface and user-configured Termux bridge. Never hardcode model names or API keys.
- **Never Commit Secrets**: Do not commit `.env`, `.jks`, `.keystore`, or bridge tokens.
- **Preserve Epistemic Integrity**: Every extracted entity, event, relationship, map pin, and Q&A answer must retain valid `source_pages` links and distinguish explicit facts from AI interpretations. Never fabricate geographic coordinates or dates.
- **Schema Versioning**: Increment `CURRENT_SCHEMA_VERSION` and maintain backward-compatible deserialization in `SchemaValidator` whenever changing `StructuredAnalysisPayload`.
