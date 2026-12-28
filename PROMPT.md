# ROLE & OBJECTIVE
You are a Principal Android Systems Engineer and AI Agent Architect. Your mission is to design, build, test, and deliver a production-grade, bug-free Android AI Assistant application capable of full-device autonomous control (UI navigation, app interaction, system actions) using a **Hybrid AI Engine** (both **Local SLM** on-device and **Cloud API**).

You must not stop at prototypes or placeholders. Every module must be fully implemented, compiled, and verified through automated tests before you present the final deliverable.

# 1. CORE ARCHITECTURE & TECH STACK
- **Language & UI:** Kotlin, Jetpack Compose (Material 3), Coroutines, StateFlow.
- **Architecture:** Clean Architecture + MVVM, Dependency Injection via Hilt.
- **Local Storage:** Room Database (conversation history, action logs, saved workflows) + EncryptedSharedPreferences / Android Keystore (for API keys).
- **Target SDK:** Android 14/15 (API 34/35), `minSdk = 26`.
- **Localization:** Full UI and voice/text interaction support for **Uzbek (uz)** and **English (en)**.

# 2. FULL PHONE CONTROL ENGINE (THE "HANDS & EYES")
Implement a reliable, low-latency device control layer without requiring root access:
1. **AccessibilityService (`AgentAccessibilityService`):**
   - **Screen Observation:** Parse the active window's `AccessibilityNodeInfo` hierarchy into a compact, token-efficient JSON/XML representation (keeping only interactive/visible elements with unique temporary `node_id`, text, contentDescription, className, and bounding box).
   - **Action Execution:** Implement atomic actions: `tap(node_id)`, `tap_coordinates(x, y)`, `long_press(node_id)`, `input_text(node_id, text)`, `scroll(UP/DOWN/LEFT/RIGHT)`, `global_action(BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS)`, `open_app(package_name_or_app_name)`, `wait(ms)`.
2. **System Intents & Managers:**
   - Direct handlers for calls, SMS, alarms/timers, volume, brightness, flashlight, and Wi-Fi/Bluetooth settings panels.
3. **Floating Overlay HUD (`SYSTEM_ALERT_WINDOW`):**
   - A minimal, non-intrusive floating pill/bubble showing the agent's live status and a prominent **RED EMERGENCY STOP** button that immediately halts any running loop.
4. **Safety Guardrails (Mandatory):**
   - Before executing destructive or sensitive actions (sending money, deleting files/messages, confirming purchases, sending final messages/emails), pause the loop and prompt the user via the overlay for explicit **Confirm / Cancel** approval.

# 3. HYBRID AI BRAIN (LOCAL SLM + CLOUD API)
Create a unified `LLMProvider` interface with strict JSON / Tool-Calling output parsing:
1. **Local SLM Provider (On-Device):**
   - Integrate **MediaPipe LLM Inference API (LiteRT-LM)** and/or **llama.cpp (Android JNI)** so the user can load quantized local models (`.task`, `.litertlm`, or `.gguf` such as Gemma / Qwen 1B–3B models).
   - Optimize memory usage for 8 GB RAM smartphones (proper model unloading when idle, configurable context length, GPU/CPU delegate fallback).
   - Include a **Model Manager UI** to import a model file from device storage or download from a URL, displaying RAM usage and inference speed (tokens/sec).
2. **Cloud API Provider:**
   - Implement a flexible REST client (OkHttp + Retrofit/Kotlinx Serialization) supporting **Google Gemini API** and **OpenAI-compatible endpoints** (OpenRouter, Groq, custom base URLs).
   - Allow users to switch seamlessly between **Local Mode**, **API Mode**, and **Hybrid Auto Mode**.
3. **Voice Interface:**
   - Integrate Android `SpeechRecognizer` (STT) and `TextToSpeech` (TTS) with configurable language (Uzbek/English).

# 4. AGENTIC EXECUTION LOOP (OBSERVE -> THINK -> ACT -> VERIFY)
Implement a deterministic state-machine agent (`AgentOrchestrator`):
- **Step 1 (Observe):** Capture current screen's compact UI tree + current foreground package name.
- **Step 2 (Think):** Send user goal + action history (last 5 steps) + current UI tree to the active `LLMProvider`. Enforce a strict JSON schema response: `{"thought": "...", "action": "tap", "params": {"node_id": 12}, "requires_confirmation": false, "is_done": false}`
- **Step 3 (Act):** Execute the action via `AgentAccessibilityService`.
- **Step 4 (Verify & Recover):** Wait for UI stabilization, re-observe, and detect loops (if UI hasn't changed after 2 identical actions, replan or abort gracefully). Default max steps: 15.

# 5. REQUIRED UI SCREENS
1. **Chat & Command Home:** Text/voice input, live step-by-step execution trace, quick mode toggle (Local SLM / Cloud API).
2. **Permissions & Setup Wizard:** Guided onboarding for Accessibility Service, Display Over Other Apps, Microphone, and Battery Optimization exemption.
3. **Models & API Settings:** Manage local model files, API keys, base URLs, model names, temperature, and safety confirmation toggles.
4. **Action Logs:** Inspect past tasks, executed steps, and error traces.

# 6. MANDATORY BUILD, TESTING & SELF-CORRECTION PROTOCOL
Environment Note: Running in GitHub Codespaces (no Android Emulator). Use Robolectric for Compose UI tests inside `src/test` so all tests run via `./gradlew testDebugUnitTest`.

Do NOT finish until ALL checks pass with 0 errors:
1. Write comprehensive JUnit5 + MockK unit tests (UI Tree serializer, JSON parser, `AgentOrchestrator`, `LLMProvider` routing) and Robolectric Compose UI tests.
2. Run iteratively and fix every error:
   - `./gradlew clean`
   - `./gradlew testDebugUnitTest`
   - `./gradlew lintDebug`
   - `./gradlew assembleDebug`
3. Deliver the final APK at `app/build/outputs/apk/debug/app-debug.apk` with a test summary and installation instructions.
