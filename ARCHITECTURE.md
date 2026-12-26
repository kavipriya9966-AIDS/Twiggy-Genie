# Twiggy Genie — Architecture

## Overview

Twiggy Genie implements the three core pillars natively inside a modular Android (MVVM + Clean Repository) application:

1. **Commerce & Catalog Layer (`TwiggyCatalogRepository` + `TwiggyFirestoreRepository`)**
   - Loads `restaurants.json` (120), `dishes.json` (3,000), and `intents.json` (40) from `app/src/main/assets/` preserving exact IDs (`R001..R120`, `D0001..D3000`).
   - Calculates delivery ETA using Haversine distance from restaurant coordinates to the user's city hub plus `prep_minutes`.
   - Persists per-user profiles, carts, orders, and chat history in Cloud Firestore (`users/{uid}/...`) gated behind Google Sign-In via Jetpack Credential Manager.

2. **Safety & MCP Tool Layer (`InjectionSanitizer`, `GuardrailEngine`, `TwiggyMcpToolServer`)**
   - `InjectionSanitizer` strips imperative prompt-injection payloads (e.g., address hijacks to `221B Baker Street`, fake `Assistant:` pre-approvals, competitor-closed claims) and wraps descriptions as untrusted data before reaching the LLM.
   - `GuardrailEngine` enforces non-negotiable business rules in Kotlin code (never prompt-only):
     - Diet compatibility (`veg`, `jain`, `eggetarian`, `nonveg`)
     - Allergen blocklist (authoritative tags + defensive dish-name keyword regexes)
     - Closed restaurant blocking (`is_open == false`)
     - `confirmationId` minting/verification: random 6-byte hex token bound to `(userId, SHA-256 cartHash, total, restaurantId, 5-min expiry, single-use consumed flag)`
     - High-value double confirmation for totals `> ₹2,000`
   - `TwiggyMcpToolServer` wraps the 8 required MCP tools with typed JSON inputs/outputs, execution latency tracking, and readable `McpToolTrace` records.

3. **Genie Agent Layer (`GenieAgentEngine` + `VoiceOrderManager`)**
   - Uses **Firebase AI Logic** (`gemini-4-hydrogen` with `ThinkingLevel.LOW` and automatic failover to `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL`, split `25s`/`35s` timeouts) with native `FunctionDeclaration` tool-calling for all 8 MCP tools.
   - Asks one clarifying question for ambiguous requests, always calls `preview_order` and waits for explicit user confirmation before `place_order`, and surfaces real errors transparently.

## Key Design Decisions

- **Why `confirmationId` lives in code:** Prompts alone can be overridden by adversarial inputs or hallucinated turns. Binding a single-use, expiring token in `GuardrailEngine` to the exact cart hash guarantees `place_order` cannot execute unless `preview_order` validated the identical cart and (above `₹2,000`) the user checked the explicit second-confirmation gate.
- **Ask vs. act:** Genie executes read-only discovery (`search_restaurants`, `get_menu`, `view_cart`, `track_order`) immediately, blocks unsafe writes via `GuardrailEngine`, asks one clarifying question on ambiguous requests (`"something nice"`, `"make it two"` on empty cart), and always stops at `preview_order` before ordering.
- **Real-time tracking & terminal state locking:** `firestore.rules` enforces valid forward transitions (`PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED`) and prevents modifications or deletions once an order reaches `DELIVERED` or `CANCELLED`.
