# PhoneAgent AI v3.8

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Jonli API Model Picker**, **SSE Streaming Chat**, **Multi-API Auto-Fallback**, **API Token & Usage Statistikasi**, **Cloud AI TTS API**, **aqlli avtomatik yashiriluvchi suzuvchi tugma**, **~12 MB Release APK**, **Overlay 1-Tap Makroslar**, **Default Assistant / Notification Reader / Tile / Widget**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v3.8)

1. **⚡ Jonli Streaming Chat (SSE):**
   - Oddiy suhbat va savol-javoblarda javob Gemini (`:streamGenerateContent?alt=sse`) yoki OpenAI-mos (`stream: true`) orqali so‘zma-so‘z darhol ekranga chiqadi.
2. **🛡️ Zaxira API Profili (Multi-API Auto-Fallback):**
   - Asosiy API 429/limit, kvota yoki 5xx/tarmoq xatosi bersa, avtomatik ravishda ikkinchi zaxira provayder/modelga (masalan, Groq / OpenRouter / Gemini) o‘tib vazifani uzmasdan davom ettiradi.
3. **🔎 API’dan Modellarni Jonli Yuklash (Dynamic Model Picker):**
   - Sozlamalarda 1 tugma bilan ulangan API’dagi mavjud Chat, TTS va STT modellarni jonli yuklab tanlash.
4. **📊 API Foydalanish Statistikasi (Usage Tracker):**
   - Jami so‘rovlar, kirish/chiqish tokenlari, Vision chaqiruvlari, Cloud TTS va zaxira qutqaruvlar hisoblagichi.

## Avvalgi bosqichlar (v2.1 → v3.7)

- **v3.7:** API orqali Cloud AI TTS model/ovoz tanlash (`CloudTtsProvider`), vazifa tugagach suzuvchi tugmani avtomatik yashirish (`START_NOT_STICKY`).
- **v3.6:** Imzolangan ~12 MB Release APK (`arm64-v8a`), suzuvchi kartada 1-bosishda makros chiplari, `WorkflowCodec` JSON eksport/import.
- **v3.5:** `AgentNotificationListenerService`, `AgentTileService`, `PhoneAgentWidgetProvider`, `PhoneAgentVoiceInteractionService`.
- **v3.0:** Room v3 Saved Workflows/Macros + `WorkManager`, Local SLM 2.0 (`tasks-genai:0.10.35`, Download Manager, 3 daqiqa Idle Auto-Unload).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```