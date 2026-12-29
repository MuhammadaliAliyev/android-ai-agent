# PhoneAgent AI v3.6

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **to‘g‘ridan-to‘g‘ri telefonga o‘rnatish uchun tayyor 12 MB Release APK** (R8 minified, `arm64-v8a`), **Overlay 1-Tap Makroslar**, **JSON Eksport/Import**, **Default Assistant / Notification Reader / Quick Settings Tile / Home Widget**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v3.6)

1. **📦 Telefonga tayyor ~12 MB imzolangan Release APK:**
   - `signingConfigs` endi maxsus keystore berilmagan bo‘lsa avtomatik debug kaliti bilan imzolaydi — `app/build/outputs/apk/release/app-release.apk` (~12 MB) hech qanday Play Store sozlamasisiz to‘g‘ridan-to‘g‘ri telefonda o‘rnatiladi va mavjud ma’lumotlarni saqlagan holda yangilanadi.
2. **⚡ Suzuvchi tugmada 1-bosishda Makroslar (`OverlayHudService`):**
   - Saqlangan faol ssenariylarning eng yuqori 3 tasi suzuvchi karta ichida binafsha `⚡ <nomi>` chip’lari bo‘lib chiqadi.
3. **💾 Ssenariylarni JSON eksport / import (`WorkflowCodec`):**
   - **Makros** bo‘limidan barcha makroslar va jadvallarni `.json` faylga zaxiralash yoki boshqa telefondan dublikatsiz import qilish.

## Avvalgi bosqichlar (v2.1 → v3.5)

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