# PhoneAgent AI v2.1

Autonomous Android AI Assistant (`com.phoneagent.app`) with **Full-Device Control**, **Privacy & Banking Protection**, **Persistent Multi-Turn Chat Memory**, **Voice Interaction (Uzbek & English)**, **Hybrid AI Engine (Cloud API + Local SLM)**, and a **Gemini Live-style Floating Round Background Bubble**.

## Yangi imkoniyatlar (v2.1)

1. **Maxfiylik va Xavfsizlik Qalqoni (`SensitiveDataRedactor` & `SafetyGuardrail`):**
   - Cloud API'ga yuborishdan oldin parol maydonlari (`[PASSWORD]`), 16 xonali karta raqamlari (`[CARD_REDACTED]`) va SMS/OTP tasdiqlash kodlari (`[OTP_REDACTED]`) avtomatik niqoblanadi.
   - **Bank va to'lov ilovalari himoyasi:** Payme, Click, Uzum Bank, TBC UZ, Paynet, Xazna, Hamkor, Ipak Yo'li va boshqa moliya ilovalari ochilganda agent ruxsatsiz ishlamaydi (sozlamalardan tahrirlash mumkin).
   - `android:allowBackup="false"` — maxfiy ma'lumotlar bulutli zaxiraga chiqib ketmaydi.

2. **Doimiy Chat Xotirasi va Kontekst (Room DB v2):**
   - Barcha suhbatlar `chat_messages` jadvalida saqlanadi (ilova yopilsa ham yo'qolmaydi) va `Migration(1, 2)` orqali eski ma'lumotlar saqlab qolinadi.
   - Oxirgi suhbat konteksti keyingi buyruqlarga qo'shib yuboriladi.

3. **Kuchaytirilgan Accessibility Dvigateli:**
   - Ko'p oynali (`multi-window`) ekranni o'qish (dialog va modal oynalarni ko'radi, PhoneAgent'ning o'z suzuvchi oynasini chiqarib tashlaydi).
   - Yangi harakatlar: `press_enter` (IME Enter), `clear_text`, `paste_text` (va `input_text` ichida avtomatik clipboard paste zaxirasi), `swipe` (maxsus koordinata bilan surish), `set_clipboard`.

4. **Arxitektura va DevOps:**
   - UI 5 ta alohida modulga ajratildi (`ChatHomeScreen`, `PermissionsWizardScreen`, `SettingsScreen`, `ActionLogsScreen`, `CommonComponents`).
   - Eski v1.0 generator skriptlari tozalandi, `release` build uchun **R8/ProGuard** yoqildi va **GitHub Actions CI/CD** (`.github/workflows/android-ci.yml`) qo'shildi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Tayyor APK manzili: `app/build/outputs/apk/debug/app-debug.apk`