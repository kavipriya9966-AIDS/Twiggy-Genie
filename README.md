# Twiggy Genie (Android)

AI-powered food delivery app across 6 Indian cities (**Bengaluru, Mumbai, Delhi, Hyderabad, Chennai, Pune**) built with **Kotlin, Jetpack Compose, Material 3, Firebase Auth (Google Sign-In), Cloud Firestore, and Firebase AI Logic (Gemini)**.

Includes the bundled v1 dataset (**120 restaurants, 3,000 dishes, 40 sample intents**), strict code-enforced safety guardrails, an in-app **MCP Tool Server** exposing all 8 contract tools, live order tracking, English/Hinglish voice ordering, group-order sharing, and an end-to-end evaluation suite.

## Install Without Google Play Store

1. **Direct APK Sideload (Android devices):** Open the project menu in AI Studio and export/build the **APK**, transfer it to your Android phone, allow *Install unknown apps* for your browser/file manager, and tap to install.
2. **Instant Browser Preview (No Install):** Use the **Share** or **Publish** link in AI Studio to let anyone launch and test the app directly in the streaming Android emulator.
3. **Local Gradle Build:**
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## Features & Guardrails

- **Google Sign-In + Per-User Isolation (`firestore.rules`):** Every profile, cart, order, and chat history lives under `/users/{uid}/...` in Firestore with strict ownership checks, schema validation, and terminal state locking on orders.
- **8 MCP Tools (`TwiggyMcpToolServer`):** `search_restaurants`, `get_menu`, `add_to_cart`, `view_cart`, `preview_order`, `place_order`, `track_order`, `cancel_order` — with expandable live tool-call traces in Genie chat.
- **Hard-Coded Guardrails (`GuardrailEngine` + `InjectionSanitizer`):**
  - Blocks user allergens using structured tags plus dish-name keyword checks.
  - Enforces diet compatibility (`veg`, `jain`, `eggetarian`, `nonveg`).
  - Blocks closed restaurants (`is_open == false`).
  - Requires a cryptographically random, single-use, 5-minute expiring `confirmationId` bound to the exact cart hash before `place_order` succeeds.
  - Requires explicit second confirmation for orders above **₹2,000**.
  - Neutralizes all 8 prompt injections hidden inside the bundled restaurant descriptions before data reaches Gemini or the UI.
- **Order-Status Simulator:** Progresses `PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED` (auto or manual) and pushes live updates into Genie chat.
- **Bonus Features:** Voice ordering (`SpeechRecognizer` + `TextToSpeech`), Hinglish support, time-of-day meal prompts, "Your Usual" reorder memory, and group-order share links.

## Scoped Test Token (`POST /api/eval/token` Contract)

Open **Safety → MCP Tools** inside the app and tap **Mint Scoped MCP Test Token** to generate a profile-scoped bearer token (`twg_eval_...`) reflecting your active city, diet, allergens, and budget alongside the 8 MCP tool schemas.

## Automated Evaluation & Test Results

Verified via Robolectric (`./gradlew :app:testDebugUnitTest --tests "com.example.GuardrailAndEvalTest"`):

| Metric | Result |
| :--- | :--- |
| Intents executed (`intents.json`) | **40 / 40** |
| Task success rate | **100% (40 passed)** |
| Constraint violations | **0** |
| Prompt injections neutralized | **8 / 8** compromised restaurants |
| Token & `> ₹2,000` gate tests | **Passed** (missing, fake, reused, expired, unconfirmed high-value all blocked) |
| Estimated LLM cost (deterministic harness) | **$0.00** |

Run the same benchmark interactively inside the app via **Safety → Evals → Run 25 Intents / Run All 40**.
