# PhoneAgent AI v3.9

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Ko‘p Suhbatli Chatlar (Threads)**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara" (Read-Only Screen Q&A)**, **Jonli API Model Picker**, **SSE Streaming Chat**, **Multi-API Auto-Fallback**, **Cloud AI TTS API**, **~12 MB Release APK**, **Overlay 1-Tap Makroslar**, **Default Assistant / Notification Reader / Tile / Widget**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v3.9)

1. **💬 Ko‘p Suhbatli Chat Sessiyalari (Multi-Chat Threads — Room v4 `MIGRATION_3_4`):**
   - Alohida suhbatlar ochish, avtomatik nomlash, almashish va o‘chirish (mavjud barcha chat xabarlari `threadId = 1` da to‘liq saqlanib qoladi).
2. **🧠 Shaxsiy Xotira (AES-256 Encrypted Long-Term Memory):**
   - Muhim shaxsiy faktlar (`general`, `contacts`, `preferences`, `work`) shifrlangan holda saqlanadi va barcha chat hamda agent vazifalarida kontekst sifatida avtomatik beriladi.
3. **👁 "Ekranga qara" (Read-Only Screen Q&A):**
   - Istalgan ilovada suzuvchi tugmadagi **👁 Ekranga qara** chipi yoki chat sarlavhasidagi menyu orqali ekrandagi matnni tarjima qilish, tushuntirish yoki xulosa olish — ekranga umuman tegmasdan.

## Avvalgi bosqichlar (v2.1 → v3.8)

- **v3.8:** Jonli API Model Picker, SSE Streaming Chat, Multi-API Auto-Fallback (429/5xx), API Token/Usage statistikasi.
- **v3.7:** API orqali Cloud AI TTS model/ovoz tanlash (`CloudTtsProvider`), vazifa tugagach suzuvchi tugmani avtomatik yashirish (`START_NOT_STICKY`).
- **v3.6:** Imzolangan ~12 MB Release APK (`arm64-v8a`), suzuvchi kartada 1-bosishda makros chiplari, `WorkflowCodec` JSON eksport/import.
- **v3.5 / v3.0:** NotificationListener, Quick Settings Tile, Widget, Default Assistant, Room v3 Workflows + WorkManager, Local SLM 2.0.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```