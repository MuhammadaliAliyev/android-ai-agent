# PhoneAgent AI v2.2

Autonomous Android AI Assistant (`com.phoneagent.app`) with **Natural Chat + Full-Device Control**, **Gemini Live Continuous Voice Mode**, **Cloud AI Audio STT 2.0 (Gemini Audio & Whisper)**, **Privacy & Banking Protection**, **Persistent Multi-Turn Chat Memory**, and a **Floating Mini-Assistant Bubble**.

## Yangi imkoniyatlar (v2.2)

1. **Tabiiy Chat + Agent Rejimi (Xatosiz suhbat):**
   - Oddiy salomlashish, savol-javob, tarjima yoki suhbat shaklidagi promt yuborilganda AI xatolik qaytarmaydi — odatiy aqlli chat yordamchisi kabi javob beradi.
   - Maxsus imkoniyatlar (`Accessibility Service`) yoqilmagan bo'lsa ham oddiy chat hamda chiroq/budilnik/sozlamalar kabi tizim buyruqlari bemalol ishlayveradi.
   - LLM oddiy matnda javob qaytarsa ham `parseOrChatFallback` uni xatosiz chiroyli javob sifatida ko'rsatadi.

2. **Haqiqiy "Gemini Live" Uzluksiz Ovozli Suhbat Rejimi:**
   - Asosiy ekranda hamda suzuvchi tugma ichida **✨ Live** tugmasi qo'shildi.
   - AI javobni ovoz chiqarib (TTS) o'qib bo'lishi bilan mikrofon avtomatik qayta tinglashga o'tadi (*hands-free*).
   - **Barge-in (Gapni bo'lish):** AI gapirayotganda bosilsa darhol to'xtab sizni eshitadi. `"to'xta"`, `"yetarli"`, `"stop"` deyish orqali Live rejim yakunlanadi.

3. **Cloud AI Audio STT 2.0 (O'zbek tili uchun yuqori aniqlik):**
   - Standart Android STT'dan tashqari **Cloud AI Audio** rejimi qo'shildi (`WavAudioRecorder` + `CloudSttProvider`):
     - **Google Gemini** tanlanganda: to'g'ridan-to'g'ri Gemini Audio multimodal tahlili orqali o'zbekcha va aralash nutqni juda aniq matnga aylantiradi.
     - **OpenAI / Groq** tanlanganda: `whisper-large-v3-turbo` / `whisper-1` ishlatiladi.

4. **Yaxshilangan Suzuvchi Yordamchi Oynasi (`OverlayHudService` 2.0):**
   - Suzuvchi kartaga **✨ Live** tugmasi, **⌨️ tezkor matn kiritish** (boshqa ilovalardan fokusni o'g'irlamaydigan aqlli rejimda) va **1 bosishda ishlaydigan tezkor buyruq chiplari** qo'shildi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Tayyor APK manzili: `app/build/outputs/apk/debug/app-debug.apk`