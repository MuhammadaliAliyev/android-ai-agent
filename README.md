# PhoneAgent AI v2.0

Autonomous Android AI Assistant (`com.phoneagent.app`) with **Full-Device Control**, **Voice Interaction (Uzbek & English)**, **Hybrid AI Engine (Cloud API + Local SLM)**, and a **Gemini Live-style Floating Round Background Bubble**.

## Yangi imkoniyatlar (v2.0)

1. **To'liq ishlovchi Ovozli Boshqaruv (Mikrofon va TTS):**
   - `RECORD_AUDIO` runtime ruxsatnomasi avtomatik so'raladi.
   - Gapirayotgan paytingizda jonli transkripsiya va ovoz balandligi animatsiyasi ko'rsatiladi.
   - Android 11–15 uchun `<queries>` va OEM telefonlar uchun tizim ovozli oynasiga avtomatik zaxira (fallback) qo'shilgan.
   - O'zbek (`uz-UZ`) va Ingliz (`en-US`) tillarida ovozli buyruq hamda TTS javob.

2. **Fonda ishlash va Gemini uslubidagi Yumaloq Suzuvchi Tugma (`OverlayHudService`):**
   - Agent vazifalari `Activity`ga bog'liq bo'lmagan `Application` darajasidagi `AgentOrchestrator` + `ForegroundService` ichida bajariladi — ilovadan chiqsangiz ham to'xtab qolmaydi.
   - Ilovadan chiqqaningizda ekranning bir chetida **magnit kabi burchakka yopishuvchi yumaloq tugma** paydo bo'ladi:
     - **Surish (Drag):** Ekranda xohlagan joyga ko'chirish mumkin, qo'yib yuborganda avtomatik eng yaqin chetga tekislanadi.
     - **Bir marta bosish:** Kichik suzuvchi boshqaruv oynasini ochadi (`🎙 Ovoz`, jonli qadam holati, `↗ Ilovani ochish`, `⏹ TO'XTATISH`).
     - **Bosib turish (Long-press):** Ilovaga kirmasdan turib darhol mikrofonni yoqadi va aytilgan buyruqni fonda bajaradi!

3. **Foydalanuvchi boshqaradigan barcha sozlamalar (`Settings`):**
   - **Max Steps (`3` – `50` qadam):** Slayder, `-`/`+` tugmalar va tezkor presetlar (`8`, `15`, `25`, `40`, `50`).
   - **Step Delay (`300` – `3000 ms`)** va **Loop Detection (`2` – `6`)**.
   - **AI Temperature (`0.0` – `1.0`)**, **API ulanishni tekshirish (Test API Connection)**, Gemini va OpenRouter/Groq/OpenAI/DeepSeek tayyor shablonlari.
   - **Local SLM (.task / .bin):** Fayl tanlagich (Scoped Storage qo'llab-quvvatlanadi), kontekst uzunligi (`256` – `2048`), RAM va `tok/s` ko'rsatkichi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Tayyor APK manzili: `app/build/outputs/apk/debug/app-debug.apk`