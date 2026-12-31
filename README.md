# PhoneAgent AI v5.3

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **⚡ 0-ms Tezkor Oflayn Buyruqlar (`InstantCommandRouter`), 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi (`⚡ Oflayn / ⚡ Xs`)**, **📊 Har bir Chat uchun Token va Sarf Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 1 Daqiqalik Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Chat Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **Har qanday ilovadan matnni belgilab so'rash (`ACTION_PROCESS_TEXT`), 📷 Kameradan rasmga olib tahlil qilish, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.3)

1. **⚡ Tezkor Oflayn Buyruqlar (`InstantCommandRouter` — 0 ms, 0 token):**
   - *"Chiroqni yoq/o'chir"*, *"Wi-Fi / Bluetooth sozlamalarini och"*, *"Ovozni ko'tar/pasaytir"*, *"Telegramni och"*, *"5 daqiqaga taymer qo'y"*, *"7:30 ga budilnik qo'y"* kabi aniq 1-qadamli buyruqlar internet va API'siz bir zumda bajariladi (murakkab ko'p qadamli buyruqlar esa avtomatik SI ga uzatiladi).
2. **🧮 Oflayn Tezkor Kalkulyator va Birliklar (`OfflineCalculator`):**
   - `12500 * 36`, `(450 + 150) / 3`, `480000 ning 15%`, `100 km necha mil?`, `36.6 C necha F`, `2.5 GB necha MB` kabi hisob-kitoblarni 0 token bilan darhol hisoblab beradi.
3. **⏱ Javob Tezligi Belgisi (`latencyMs`, Room v6 `MIGRATION_5_6`):**
   - Har bir SI javobi ostida necha soniyada kelgani (`⚡ 0.8s`) yoki oflayn bajarilgani (`⚡ Oflayn`) ko'rinadi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```