# PhoneAgent AI v4.1

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Ovoz 3.0 (Audio Focus, TTS tezlik & LRU kesh)**, **Ilova Xotirasi Nazorati (Auto-Clean)**, **4 ta tartibli Sozlamalar bo‘limi**, **Deep Automation 2.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara"**, **Jonli API Model Picker**, **SSE Streaming Chat**, **Multi-API Auto-Fallback**, **Cloud AI TTS API**, **~12 MB Release APK**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v4.1)

1. **🧹 Ilova Xotirasi Nazorati (`StorageHygieneManager` + `PhoneAgentApp`):**
   - Ma’lumotlar cheksiz o‘sib ketmasligi uchun ilova ishga tushganda avtomatik cheklov ishlaydi: **maks. 300 chat xabari**, **maks. 250 harakat logi**, va **maks. 25 fayl / 10 MB LRU Cloud TTS audio keshi**.
   - Sozlamalarda bazaning, TTS keshning va oflayn modellarning aniq hajmi ko‘rinadi hamda 1 bosishda **Keshni tozalash** / **Loglarni tozalash** mavjud.
2. **🗂 Tartibli 4-Bo‘limli Sozlamalar (`SettingsScreen`):**
   - Bitta uzun oyna o‘rniga 4 ta qulay bo‘limga ajratildi: **🤖 AI & API**, **🎙 Ovoz & UI**, **🛡 Xavfsizlik**, va **🧹 Xotira**.
3. **🔊 Ovoz 3.0 (`VoiceManager` + `MainActivity`):**
   - **Audio Focus (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`):** agent gapirayotganda musiqa/YouTube yumshoq pasayadi va tugagach davom etadi.
   - **TTS Tezligi (`0.75x–1.50x`)** va **LRU Disk Audio Kesh** (takroriy frazalarda API limitini tejaydi).
   - **Silkitib uyg‘otish (Shake-to-Ask):** ilova ochiq paytida telefonni silkitib Live ovozli rejimni yoqish.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```