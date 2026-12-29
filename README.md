# PhoneAgent AI v3.5

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) with **System-Level Integration (Default Assistant, Notification Reader/Reply, Quick Settings Tile, Home Widget)**, **Saved Workflows/Macros & Schedules**, **Local SLM 2.0 (MediaPipe 0.10.35 + Download Manager)**, **Vision Set-of-Mark Screen Understanding**, **Gemini Live Continuous Voice Mode**, **Cloud AI Audio STT 2.0**, and **Privacy & Banking Shield**.

## Yangi imkoniyatlar (v3.5)

1. **🔔 Bildirishnomalarni o‘qish va javob berish (`AgentNotificationListenerService`):**
   - Ilovani ochmasdan oxirgi Telegram/SMS xabarlarni o‘qish (`read_notifications`) va `RemoteInput` orqali to‘g‘ridan-to‘g‘ri javob yozish (`reply_notification`, foydalanuvchi tasdig‘i bilan).
   - **Maxfiylik:** OTP, parol va karta raqamlari avtomatik `[OTP_REDACTED]` / `[CARD_REDACTED]` ga almashtiriladi.
2. **⚡ Quick Settings Tile & Home Screen Widget:**
   - Yuqori pardadan (`AgentTileService`) 1 bosishda yumaloq suzuvchi tugmani yoqish/o‘chirish.
   - Bosh ekranda ixcham vidjet (`PhoneAgentWidgetProvider`) — ilova va ovozli yordamchiga tezkor kirish.
3. **🎙 Default Digital Assistant (`VoiceInteractionService`):**
   - Quvvat tugmasini bosib turganda yoki burchakdan surilganda PhoneAgent AI ochilishi.

## Avvalgi asosiy yangilanishlar (v3.0)

- **Saqlangan Ssenariylar (Makroslar) va `WorkManager` jadvali:** Room v3 (`SavedWorkflowEntity`), 0-LLM makro qayta ijro (avtomatik LLM fallback bilan), kunlik/interval jadval, **Makros** bo‘limi.
- **Local SLM 2.0:** `tasks-genai:0.10.35`, `Auto`/`CPU`/`GPU` delegate tanlovi, 3 daqiqalik **Idle Auto-Unload** taymeri, model katalogi va HTTP Range resume Download Manager.
- **APK hajmi optimizatsiyasi:** `arm64-v8a` + `useLegacyPackaging = true` (debug APK ~30 MB, R8 release APK ~12 MB; hamma ABI uchun `-PincludeAllAbis=true`).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew assembleRelease
```

Tayyor APK manzili: `app/build/outputs/apk/debug/app-debug.apk`