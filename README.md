# PhoneAgent AI v3.7

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Cloud AI TTS API (Gemini TTS / OpenAI `/audio/speech`)**, **aqlli avtomatik yashiriluvchi suzuvchi tugma**, **to‘g‘ridan-to‘g‘ri telefonga o‘rnatish uchun tayyor ~12 MB Release APK**, **Overlay 1-Tap Makroslar**, **JSON Eksport/Import**, **Default Assistant / Notification Reader / Quick Settings Tile / Home Widget**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v3.7)

1. **🔊 API orqali Cloud AI TTS model va ovoz tanlash (`CloudTtsProvider`):**
   - Sozlamalarda **Android (Tezkor)** yoki **Cloud AI TTS (Tabiiy)** dvigatelini tanlash mumkin.
   - **Google Gemini TTS** (`gemini-2.5-flash-preview-tts`, `gemini-2.5-pro-preview-tts` + `Kore`, `Puck`, `Charon`, `Aoede`, `Fenrir`, `Zephyr` ovozlari) hamda **OpenAI / mos API** (`/audio/speech`, `gpt-4o-mini-tts`, `tts-1`, `tts-1-hd` + `alloy`, `nova`, `shimmer`, `echo`, `onyx`, `fable`) qo‘llab-quvvatlanadi.
   - API xatolik bersa yoki oflayn bo‘lsa, avtomatik Android TTS zaxirasiga o‘tadi (Live suhbat uzilmaydi).
2. **🫧 Vazifa tugagach yumaloq tugma avtomatik yashirilishi (`OverlayHudService`):**
   - Standart holatda (**Vazifa tugagach avtomatik yashirish** yoqilgan): barcha vazifa va ovozli javob tugagach ~2.2 soniyadan so‘ng suzuvchi tugma hamda fon xizmati o‘zi yopiladi va boshqa ilovalardan foydalanayotganingizda o‘z-o‘zidan qayta chiqib qolmaydi (`START_NOT_STICKY`).

## Avvalgi bosqichlar (v2.1 → v3.6)

- **v3.6:** Imzolangan ~12 MB Release APK (`arm64-v8a`), suzuvchi kartada 1-bosishda makros chiplari, `WorkflowCodec` JSON eksport/import.
- **v3.5:** `AgentNotificationListenerService` (OTP/karta niqoblash + `RemoteInput` javob), `AgentTileService`, `PhoneAgentWidgetProvider`, `PhoneAgentVoiceInteractionService`.
- **v3.0:** Room v3 Saved Workflows/Macros + `WorkManager` jadvali, Local SLM 2.0 (`tasks-genai:0.10.35`, `Auto`/`CPU`/`GPU`, 3 daqiqa Idle Auto-Unload, model katalogi va HTTP Range Download Manager).
- **v2.5 / v2.2 / v2.1:** Set-of-Mark Vision, parol skrinshot qoraytirish, Gemini Live ovoz, Cloud AI Audio STT, PII Redactor va bank ilovalari himoyasi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```

Tayyor o‘rnatiladigan APK: `app/build/outputs/apk/release/app-release.apk`