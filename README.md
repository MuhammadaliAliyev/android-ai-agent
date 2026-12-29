# PhoneAgent AI v3.0

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) with **Saved Workflows/Macros & Schedules**, **Local SLM 2.0 (MediaPipe 0.10.35 + Download Manager)**, **Vision Set-of-Mark Screen Understanding**, **Gemini Live Continuous Voice Mode**, **Cloud AI Audio STT 2.0**, **Privacy & Banking Shield**, and **Floating Mini-Assistant Bubble**.

## Yangi imkoniyatlar (v3.0)

1. **⚡ Saqlangan Ssenariylar (Makroslar) va `WorkManager` jadvali (v3.0a):**
   - Room v3 (`SavedWorkflowEntity`, `MIGRATION_2_3`) orqali vazifalarni doimiy saqlash.
   - Muvaffaqiyatli tugagan vazifalarning xavfsiz qadamlarini avtomatik yozib olish (`parol`, `OTP` va karta ma’lumotlari chiqarib tashlanadi).
   - **0-LLM Makro qayta ijro:** yozilgan qadamlar AI chaqiruvisiz bajariladi, ekran o‘zgarsa avtomatik LLM fallback ishlaydi.
   - **Jadval (`WorkManager`):** kunlik (`HH:MM`) va interval (`1–168 soat`) avtomatik ishga tushirish.
   - Yangi **Makros / Macros** bo‘limi (tayyor shablonlar, qo‘shish/tahrirlash/o‘chirish, 1 bosishda ishga tushirish).

2. **🧠 Local SLM 2.0 — Oflayn AI (v3.0b):**
   - `com.google.mediapipe:tasks-genai:0.10.35` ga yangilandi.
   - **Delegate tanlovi:** `Auto`, `CPU`, `GPU` (GPU xato bersa avtomatik CPU fallback).
   - **Idle Auto-Unload taymeri:** model ishlatilmasa belgilangan daqiqadan keyin (standart **3 daqiqa**) RAMdan avtomatik bo‘shatiladi.
   - **Model katalogi va Download Manager:** RAM mosligi tekshiruvi (`RAM OK` / `Tight RAM` / `Low RAM`), to‘g‘ridan-to‘g‘ri URL orqali HTTP Range resume bilan yuklab olish, progress, bekor qilish va o‘chirish ([LocalSlmSection.kt](app/src/main/java/com/phoneagent/app/ui/screens/LocalSlmSection.kt)).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Tayyor APK manzili: `app/build/outputs/apk/debug/app-debug.apk`